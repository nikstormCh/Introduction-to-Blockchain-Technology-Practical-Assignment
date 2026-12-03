param(
    [string]$PostgresBin = 'C:\Program Files\PostgreSQL\18\bin',
    [ValidateRange(1024, 65535)][int]$Port = (Get-Random -Minimum 49152 -Maximum 65000),
    [switch]$VerifyBlockchain,
    [string]$EvaluationDirectory,
    [switch]$LiveDemoOnly
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$postgresControl = Join-Path $PostgresBin 'pg_ctl.exe'
$postgresClient = Join-Path $PostgresBin 'psql.exe'
$initializeCluster = Join-Path $PostgresBin 'initdb.exe'
foreach ($tool in @($postgresControl, $postgresClient, $initializeCluster)) {
    if (-not (Test-Path -LiteralPath $tool -PathType Leaf)) { throw "Missing PostgreSQL tool: $tool" }
}

if ($EvaluationDirectory -and !$VerifyBlockchain) { throw 'Evaluation requires the isolated test registry.' }
if ($LiveDemoOnly -and !$EvaluationDirectory) { throw 'Specify an evaluation output directory.' }
if ($VerifyBlockchain) {
    $testRpc = [uri]$env:PROOF_BLOCKCHAIN_RPC_URL
    if (!$testRpc.IsLoopback -or $env:PROOF_BLOCKCHAIN_CHAIN_ID -ne '31337' -or
        !$env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS -or !$env:PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS) {
        throw 'Use a deployed test registry on a loopback RPC endpoint with explicit chain ID 31337.'
    }
}

$temporaryParent = (Get-Item -LiteralPath ([IO.Path]::GetTempPath())).FullName
$runName = 'proof-evidence-' + [Guid]::NewGuid().ToString('N')
$runDirectory = (New-Item -Type Directory -Path (Join-Path $temporaryParent $runName)).FullName
$clusterDirectory = Join-Path $runDirectory 'cluster'
$passwordFile = Join-Path $runDirectory 'init-password'
$serverLog = Join-Path $runDirectory 'postgres.log'
$previousSettings = @{}
foreach ($name in @('PGPASSWORD','PROOF_TEST_APP_PASSWORD','SPRING_DATASOURCE_URL','SPRING_DATASOURCE_USERNAME',
                    'SPRING_DATASOURCE_PASSWORD','PROOF_RESTART_CHECK_DIR','PROOF_RESTART_PHASE','PROOF_TEST_BLOCKCHAIN',
                    'PROOF_STEP8_MEASURE','PROOF_STEP8_OUTPUT')) {
    $previousSettings[$name] = [Environment]::GetEnvironmentVariable($name)
}

function Confirm-CommandSucceeded([string]$description) {
    if ($LASTEXITCODE -ne 0) { throw "$description failed with exit code $LASTEXITCODE" }
}

Push-Location $repositoryRoot
try {
    $env:PGPASSWORD = [Guid]::NewGuid().ToString('N')
    $env:PROOF_TEST_APP_PASSWORD = [Guid]::NewGuid().ToString('N')
    Set-Content -LiteralPath $passwordFile -Value $env:PGPASSWORD -Encoding Ascii
    & $initializeCluster -D $clusterDirectory -U test_owner -A scram-sha-256 "--pwfile=$passwordFile" --encoding=UTF8 --locale=C
    Confirm-CommandSucceeded 'Cluster initialization'
    Remove-Item -LiteralPath $passwordFile
    & $postgresControl -D $clusterDirectory -l $serverLog -o "-h 127.0.0.1 -p $Port" -w start
    Confirm-CommandSucceeded 'Starting the private test server'

    $clientArgs = @('-X','-w','-h','127.0.0.1','-p',$Port,'-U','test_owner','-v','ON_ERROR_STOP=1')
    & $postgresClient @clientArgs -d postgres -c 'CREATE DATABASE proof_of_prompt_test'
    Confirm-CommandSucceeded 'Creating the test database'
    & $postgresClient @clientArgs -d proof_of_prompt_test -f 'src/main/resources/db/step3-evidence.sql'
    Confirm-CommandSucceeded 'Installing the schema'
    @'
\getenv app_password PROOF_TEST_APP_PASSWORD
CREATE ROLE evidence_test_app LOGIN PASSWORD :'app_password';
GRANT CONNECT ON DATABASE proof_of_prompt_test TO evidence_test_app;
GRANT USAGE ON SCHEMA proof_of_prompt TO evidence_test_app;
GRANT SELECT, INSERT ON ALL TABLES IN SCHEMA proof_of_prompt TO evidence_test_app;
ALTER TABLE proof_of_prompt.request_messages ADD CONSTRAINT simulate_message_insert_failure
    CHECK (message_content_utf8 <> convert_to('Trigger the test-only constraint', 'UTF8'));
'@ | & $postgresClient @clientArgs -d proof_of_prompt_test -f -
    Confirm-CommandSucceeded 'Preparing the test role and rollback fixture'
    & $postgresClient @clientArgs -d proof_of_prompt_test -v 'app_role=evidence_test_app' -f 'src/main/resources/db/step4-model-executions.sql'
    Confirm-CommandSucceeded 'Installing model execution storage'
    & $postgresClient @clientArgs -d proof_of_prompt_test -v 'app_role=evidence_test_app' -f 'src/main/resources/db/step6-blockchain-references.sql'
    Confirm-CommandSucceeded 'Installing blockchain reference storage'
    & $postgresClient @clientArgs -d proof_of_prompt_test -v 'app_role=evidence_test_app' -f 'src/main/resources/db/step7-blockchain-submissions.sql'
    Confirm-CommandSucceeded 'Installing blockchain submission storage'

    $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:$Port/proof_of_prompt_test"
    $env:SPRING_DATASOURCE_USERNAME = 'evidence_test_app'
    $env:SPRING_DATASOURCE_PASSWORD = $env:PROOF_TEST_APP_PASSWORD
    $env:PROOF_RESTART_CHECK_DIR = $runDirectory
    $env:PROOF_RESTART_PHASE = 'write'
    $env:PROOF_TEST_BLOCKCHAIN = if ($VerifyBlockchain) { 'true' } else { 'false' }
    $env:PROOF_STEP8_MEASURE = if ($EvaluationDirectory -and !$LiveDemoOnly) { 'true' } else { 'false' }
    if ($EvaluationDirectory) {
        $env:PROOF_STEP8_OUTPUT = (Resolve-Path -LiteralPath $EvaluationDirectory).Path
        & $postgresClient @clientArgs -d proof_of_prompt_test -c 'CREATE TABLE public.step8_local_log (id uuid PRIMARY KEY, messages bytea NOT NULL, response text); GRANT SELECT, INSERT, UPDATE ON public.step8_local_log TO evidence_test_app'
        Confirm-CommandSucceeded 'Creating the evaluation-only logging baseline'
        & $postgresClient @clientArgs -d proof_of_prompt_test -c 'CREATE ROLE step8_reader NOLOGIN'
        Confirm-CommandSucceeded 'Creating unprivileged test role'
        $privileges = & $postgresClient @clientArgs -d proof_of_prompt_test -At -c "SELECT has_table_privilege('evidence_test_app','proof_of_prompt.request_messages','SELECT'), has_table_privilege('step8_reader','proof_of_prompt.request_messages','SELECT')"
        Confirm-CommandSucceeded 'Checking private message table privileges'
        if ($privileges -ne 't|f') { throw "Unexpected message table privileges: $privileges" }
        @{appRoleCanRead=$true; unprivilegedRoleCanRead=$false; relation='proof_of_prompt.request_messages'} |
            ConvertTo-Json | Set-Content -Encoding UTF8 (Join-Path $EvaluationDirectory 'database-access.json')
        $testStart = [DateTime]::UtcNow
    }
    & .\mvnw.cmd test
    Confirm-CommandSucceeded 'Writing evidence and running regression tests'
    if (-not (Test-Path (Join-Path $runDirectory 'receipt-hash'))) { throw 'The write test did not complete' }
    if ($EvaluationDirectory) {
        $testCases = foreach ($file in (Get-ChildItem target/surefire-reports/TEST-*.xml | Where-Object LastWriteTimeUtc -ge $testStart)) {
            [xml]$suite = Get-Content -Raw -LiteralPath $file.FullName
            foreach ($case in $suite.testsuite.testcase) {
                [ordered]@{ test = $case.classname + '.' + $case.name; result = if ($case.SelectSingleNode('skipped')) { 'skipped' } else { 'passed' } }
            }
        }
        $testCases | ConvertTo-Json | Set-Content -Encoding UTF8 (Join-Path $EvaluationDirectory 'regression.json')
    }

    if ($VerifyBlockchain) {
        $classPathFile = Join-Path $runDirectory 'classpath.txt'
        & .\mvnw.cmd "-Dmdep.outputFile=$classPathFile" '-DincludeScope=runtime' dependency:build-classpath
        Confirm-CommandSucceeded 'Preparing the verifier classpath'
        $classPath = (Join-Path $repositoryRoot 'target/classes') + ';' + (Get-Content -Raw $classPathFile).Trim()
        $appPackage = 'ee.ut.proofofprompt.proof_of_prompt'
        $requestId = (Get-Content -Raw (Join-Path $runDirectory 'request-id')).Trim()
        $earlyPackage = Join-Path $runDirectory 'before-registration.json'
        $confirmedPackage = Join-Path $runDirectory 'after-registration.json'
        $publicKey = Join-Path $runDirectory 'public-key'
        & java -cp $classPath "$appPackage.verification.ExportDisclosureCommand" $requestId 1 $earlyPackage
        Confirm-CommandSucceeded 'Exporting before registration'
        & java -cp $classPath "$appPackage.blockchain.RegisterReceiptCommand" $requestId
        Confirm-CommandSucceeded 'Publishing and storing the transaction reference'
        if ($EvaluationDirectory) {
            $demoDependencies = Join-Path $runDirectory 'demo-classpath.txt'
            & .\mvnw.cmd "-Dmdep.outputFile=$demoDependencies" '-DincludeScope=test' dependency:build-classpath
            Confirm-CommandSucceeded 'Preparing the instrumented operator classpath'
            $demoClassPath = (Join-Path $repositoryRoot 'target/classes') + ';' + (Get-Content -Raw $demoDependencies).Trim()
            & "$PSScriptRoot/Invoke-Step8WebDemo.ps1" -Phase Operator -OutputDirectory $EvaluationDirectory -RunDirectory $runDirectory -ClassPath $demoClassPath -LiveGroq:$LiveDemoOnly
        }
    }
    & $postgresControl -D $clusterDirectory -l $serverLog -m fast -w restart
    Confirm-CommandSucceeded 'Restarting the same PostgreSQL cluster'
    $env:PROOF_RESTART_PHASE = 'read'
    & .\mvnw.cmd '-Dtest=PostgresEvidenceRestartTest#restoreTheOriginalSignedReceiptAndDiscloseOneMessage' test
    Confirm-CommandSucceeded 'Verifying evidence in a fresh application process'
    if (-not (Test-Path (Join-Path $runDirectory 'verified-after-restart'))) { throw 'The read test did not complete' }
    if ($VerifyBlockchain) {
        & java -cp $classPath "$appPackage.verification.ExportDisclosureCommand" $requestId 1 $confirmedPackage
        Confirm-CommandSucceeded 'Exporting with the restored transaction reference'
        & $postgresControl -D $clusterDirectory -m fast -w stop
        Confirm-CommandSucceeded 'Stopping the test database before independent verification'
        Remove-Item Env:SPRING_DATASOURCE_PASSWORD,Env:PROOF_TEST_APP_PASSWORD,Env:PGPASSWORD
        $early = & java -cp $classPath "$appPackage.verification.VerifyDisclosureCommand" $earlyPackage $requestId $publicKey
        if ($LASTEXITCODE -ne 3 -or ($early | ConvertFrom-Json).status -ne 'ERROR') { throw 'Expected missing-reference ERROR' }
        $confirmed = & java -cp $classPath "$appPackage.verification.VerifyDisclosureCommand" $confirmedPackage $requestId $publicKey
        Confirm-CommandSucceeded 'Verifying with the database stopped'
        if (($confirmed | ConvertFrom-Json).status -ne 'VALID') { throw 'Expected confirmed evidence' }
        Write-Output $early
        Write-Output $confirmed
        if ($EvaluationDirectory) {
            [ordered]@{ restoredAfterRestart = (Test-Path (Join-Path $runDirectory 'verified-after-restart'));
                beforeRegistration = ($early | ConvertFrom-Json); confirmedWithDatabaseStopped = ($confirmed | ConvertFrom-Json) } |
                ConvertTo-Json -Depth 4 | Set-Content -Encoding UTF8 (Join-Path $EvaluationDirectory 'restart.json')
            & "$PSScriptRoot/Invoke-Step8WebDemo.ps1" -Phase Investigator -OutputDirectory $EvaluationDirectory -RunDirectory $runDirectory -ClassPath $classPath
            $runningRpc = $env:PROOF_BLOCKCHAIN_RPC_URL
            try {
                # The private PostgreSQL listener on this port has been stopped.
                $env:PROOF_BLOCKCHAIN_RPC_URL = "http://127.0.0.1:$Port"
                $offline = & java -cp $classPath "$appPackage.verification.VerifyDisclosureCommand" $confirmedPackage $requestId $publicKey
                $offlineResult = $offline | ConvertFrom-Json
                if ($LASTEXITCODE -ne 3 -or $offlineResult.status -ne 'ERROR' -or
                    $offlineResult.explanation -notlike '*Cannot connect to the configured blockchain RPC endpoint*') {
                    throw 'Expected an explanation of the unavailable RPC endpoint'
                }
                $offline | Set-Content -Encoding UTF8 (Join-Path $EvaluationDirectory 'unavailable-rpc.json')
            } finally { $env:PROOF_BLOCKCHAIN_RPC_URL = $runningRpc }
        }
    }
} finally {
    Pop-Location
    foreach ($name in $previousSettings.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previousSettings[$name])
    }
    if (Test-Path -LiteralPath (Join-Path $clusterDirectory 'postmaster.pid')) {
        & $postgresControl -D $clusterDirectory -m fast -w stop
        Confirm-CommandSucceeded 'Stopping the private test server'
    }
    $resolvedRunDirectory = (Get-Item -LiteralPath $runDirectory).FullName
    $expectedRunDirectory = [IO.Path]::GetFullPath((Join-Path $temporaryParent $runName))
    if ($resolvedRunDirectory -ne $expectedRunDirectory) { throw 'Unexpected cleanup path' }
    Remove-Item -LiteralPath $resolvedRunDirectory -Recurse -Force
}
