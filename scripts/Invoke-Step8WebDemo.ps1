param(
    [ValidateSet('Operator','Investigator')][string]$Phase,
    [string]$OutputDirectory,
    [string]$RunDirectory,
    [string]$ClassPath,
    [switch]$LiveGroq
)

$ErrorActionPreference = 'Stop'
$previous = @{}
foreach ($name in @('PROOF_SIGNING_KEYSTORE','PROOF_SIGNING_PASSWORD','GROQ_API_KEY','PROOF_MODEL_ID',
    'PROOF_SYSTEM_INSTRUCTION','PROOF_DEVELOPER_INSTRUCTION','NODE_PATH')) {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name)
}
try {
    if (!$env:NODE_PATH) {
        $bundled = Join-Path $env:USERPROFILE '.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules'
        if (Test-Path "$bundled/playwright") { $env:NODE_PATH = $bundled }
    }
    if ($Phase -eq 'Operator') {
        $env:PROOF_SIGNING_KEYSTORE = Join-Path $RunDirectory 'step8-demo-signer.p12'
        $env:PROOF_SIGNING_PASSWORD = [guid]::NewGuid().ToString('N')
        & keytool -genkeypair -alias receipt-signer -keystore $env:PROOF_SIGNING_KEYSTORE -storetype PKCS12 -keyalg Ed25519 -dname 'CN=Step 8 experiment' -validity 365 -storepass:env PROOF_SIGNING_PASSWORD
        if ($LASTEXITCODE) { throw 'Could not create isolated demo key' }
        & keytool -exportcert -alias receipt-signer -keystore $env:PROOF_SIGNING_KEYSTORE -storepass:env PROOF_SIGNING_PASSWORD -file "$OutputDirectory/signer.cer"
        if ($LASTEXITCODE) { throw 'Could not export public certificate' }
        $env:PROOF_SYSTEM_INSTRUCTION = 'Answer in one short sentence.'
        $env:PROOF_DEVELOPER_INSTRUCTION = ''
        if ($LiveGroq) {
            if (!$env:GROQ_API_KEY) {
                $secret = Read-Host 'Groq API key (one live request)' -AsSecureString
                try { $env:GROQ_API_KEY = [Net.NetworkCredential]::new('', $secret).Password } finally { $secret.Dispose() }
            }
            if (!$env:GROQ_API_KEY) { throw 'No Groq API key supplied' }
        } else {
            $env:GROQ_API_KEY = 'local-fixture'
        }
    }
    $mode = if ($LiveGroq) { 'live' } else { 'controlled' }
    & node "$PSScriptRoot/step8-web-demo.cjs" $Phase $OutputDirectory $RunDirectory $ClassPath $mode
    if ($LASTEXITCODE) { throw "$Phase demonstration failed" }
} finally {
    foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name, $previous[$name]) }
}
