param([ValidateRange(1, 65535)][int]$Port = 8081)

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not $env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS) {
    throw 'Set PROOF_BLOCKCHAIN_REGISTRY_ADDRESS to the independently trusted registry address.'
}
Push-Location $repositoryRoot
try {
    & .\mvnw.cmd '-Dspring-boot.run.main-class=ee.ut.proofofprompt.proof_of_prompt.verification.InvestigatorApplication' "-Dspring-boot.run.arguments=--server.port=$Port" spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw 'Investigator startup or execution failed.' }
} finally {
    Pop-Location
}
