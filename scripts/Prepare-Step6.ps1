param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^0x[0-9a-fA-F]{40}$')]
    [string]$RegistryAddress,
    [ValidatePattern('^0x[0-9a-fA-F]{40}$')]
    [string]$PublisherAddress = '0xf39fd6e51aad88f6f4ce6ab8827279cfffb92266',
    [string]$RpcUrl = 'http://127.0.0.1:8545',
    [ValidateRange(1, 65535)][int]$DatabasePort = 5432,
    [string]$SigningKeystore = (Join-Path $env:LOCALAPPDATA 'ProofOfPrompt/receipt-signer.p12')
)

# Dot-source this script so its environment settings and output paths remain in the operator's shell.
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not (Test-Path -LiteralPath $SigningKeystore -PathType Leaf)) {
    throw "Signing keystore not found: $SigningKeystore"
}
$rpcEndpoint = [uri]$RpcUrl
if (-not $rpcEndpoint.IsAbsoluteUri -or $rpcEndpoint.Scheme -notin @('http', 'https')) {
    throw 'Expected an absolute HTTP RPC URL.'
}

Push-Location $repositoryRoot
try {
    & .\mvnw.cmd compile dependency:build-classpath '-Dmdep.outputFile=target/runtime-classpath.txt' '-DincludeScope=runtime'
    if ($LASTEXITCODE -ne 0) { throw 'Compilation or classpath preparation failed.' }

    $step6ClassPath = (Join-Path $repositoryRoot 'target/classes') + ';' +
        (Get-Content -Raw -LiteralPath 'target/runtime-classpath.txt').Trim()
    $step6Package = 'ee.ut.proofofprompt.proof_of_prompt'
    $runName = (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [Guid]::NewGuid().ToString('N').Substring(0, 8)
    $step6Directory = Join-Path $repositoryRoot "target/step6/$runName"
    [void][IO.Directory]::CreateDirectory($step6Directory)
    $step6Certificate = Join-Path $step6Directory 'receipt-signer-public.pem'
    $step6Disclosure = Join-Path $step6Directory 'disclosure.json'

    & keytool -exportcert -rfc -alias receipt-signer -keystore $SigningKeystore -file $step6Certificate
    if ($LASTEXITCODE -ne 0) { throw 'Public certificate export failed. Check the keystore password.' }

    $env:PROOF_DATABASE_URL = "jdbc:postgresql://127.0.0.1:$DatabasePort/proof_of_prompt"
    $env:PROOF_DATABASE_USER = 'proof_of_prompt_app'
    $env:PROOF_DATABASE_PASSWORD = [Net.NetworkCredential]::new('',
        (Read-Host 'Password for proof_of_prompt_app' -AsSecureString)).Password
    $env:PROOF_BLOCKCHAIN_RPC_URL = $RpcUrl
    $env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
    $env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS = $RegistryAddress
    $env:PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS = $PublisherAddress
    $env:PROOF_BLOCKCHAIN_CONFIRMATIONS = '1'

    Write-Output "Prepared directory: $step6Directory"
    Write-Output "Public certificate: $step6Certificate"
    Write-Output 'Settings remain in this PowerShell session when the script is dot-sourced.'
} finally {
    Pop-Location
}
