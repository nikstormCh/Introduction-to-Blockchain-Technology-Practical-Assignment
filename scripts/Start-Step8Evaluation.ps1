param(
    [string]$PostgresBin = 'C:\Program Files\PostgreSQL\18\bin',
    [switch]$LiveDemoOnly
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/..").Path
$blockchain = Join-Path $root 'blockchain'
$output = (New-Item -ItemType Directory -Path (Join-Path $root ('target/step8/' + [guid]::NewGuid().ToString('N')) ) -Force).FullName
$node = $null
$previous = @{}
foreach ($name in @('PROOF_BLOCKCHAIN_RPC_URL','PROOF_BLOCKCHAIN_CHAIN_ID','PROOF_BLOCKCHAIN_REGISTRY_ADDRESS',
                    'PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS','PROOF_BLOCKCHAIN_CONFIRMATIONS')) {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name)
}

function Invoke-TestRpc([string]$method, [array]$parameters) {
    $body = @{jsonrpc='2.0'; id=1; method=$method; params=$parameters} | ConvertTo-Json -Compress -Depth 6
    $reply = Invoke-RestMethod -Uri $env:PROOF_BLOCKCHAIN_RPC_URL -Method Post -ContentType 'application/json' -Body $body -TimeoutSec 5
    if ($reply.error) { throw $reply.error.message }
    return $reply.result
}

Push-Location $blockchain
try {
    Write-Output "Evaluation directory: $output"
    $hardhat = 'node_modules/hardhat/dist/src/cli.js'
    if (!(Test-Path $hardhat)) { throw 'Install blockchain/package-lock.json dependencies with npm ci in blockchain first.' }
    & node $hardhat compile
    if ($LASTEXITCODE) { throw 'Hardhat compilation failed' }
    $artifact = Get-Content -Raw 'artifacts/contracts/ReceiptRegistry.sol/ReceiptRegistry.json' | ConvertFrom-Json
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    $listener.Start()
    try { $port = $listener.LocalEndpoint.Port } finally { $listener.Stop() }
    $env:PROOF_BLOCKCHAIN_RPC_URL = "http://127.0.0.1:$port"
    $env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
    $env:PROOF_BLOCKCHAIN_CONFIRMATIONS = '1'
    $node = Start-Process -FilePath (Get-Command node).Source -WorkingDirectory $blockchain -WindowStyle Hidden -PassThru -ArgumentList @($hardhat,'node','--network','hardhatMainnet','--hostname','127.0.0.1','--port',$port) -RedirectStandardOutput "$output/node.log" -RedirectStandardError "$output/node-error.log"
    $ready = $false
    for ($i = 0; $i -lt 40; $i++) {
        if ($node.HasExited) { throw "Private Hardhat node exited. See $output/node-error.log" }
        try { $ready = (Invoke-TestRpc 'eth_chainId' @()) -eq '0x7a69' } catch { }
        if ($ready) { break }
        Start-Sleep -Milliseconds 250
    }
    if (!$ready -or $node.HasExited) { throw 'Private chain did not start' }
    $publisher = @(Invoke-TestRpc 'eth_accounts' @())[0]
    $deployment = Invoke-TestRpc 'eth_sendTransaction' @(@{from=$publisher; data=$artifact.bytecode + $publisher.Substring(2).PadLeft(64,'0'); gas='0x400000'})
    $receipt = Invoke-TestRpc 'eth_getTransactionReceipt' @($deployment)
    if ($receipt.status -ne '0x1' -or !$receipt.contractAddress) { throw 'Registry deployment failed' }
    $env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS = $receipt.contractAddress
    $env:PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS = $publisher
    $cpu = Get-ItemProperty 'HKLM:\HARDWARE\DESCRIPTION\System\CentralProcessor\0'
    $hardhatVersion = (Get-Content -Raw 'node_modules/hardhat/package.json' | ConvertFrom-Json).version
    & node $hardhat test test/ReceiptRegistry.ts | Tee-Object -FilePath "$output/contract-test.txt"
    if ($LASTEXITCODE) { throw 'ReceiptRegistry contract test failed' }
    $jdk = Get-Command java
    $javaVersion = [Diagnostics.FileVersionInfo]::GetVersionInfo($jdk.Source).ProductVersion
    [ordered]@{
        startedUtc = [DateTime]::UtcNow.ToString('o'); os = [Environment]::OSVersion.VersionString;
        cpu = $cpu.ProcessorNameString.Trim(); logicalProcessors = [Environment]::ProcessorCount;
        java = $javaVersion; node = (& node --version); hardhat = $hardhatVersion;
        postgres = (& "$PostgresBin/postgres.exe" --version); chainId = 31337; registry = $receipt.contractAddress;
        deployment = $deployment; publisher = $publisher; confirmations = 1; automine = $true;
        warmups = 5; repetitions = 30; liveDemoOnly = [bool]$LiveDemoOnly;
        gitHead = (& git rev-parse HEAD); solidity = '0.8.34'; registrySourceSha256 = (Get-FileHash 'contracts/ReceiptRegistry.sol').Hash
    } | ConvertTo-Json | Set-Content -Encoding UTF8 "$output/environment.json"
    $sources = @(Get-ChildItem "$root/src" -Recurse -File) + @(Get-ChildItem "$root/scripts" -File -Include '*.ps1','*.cjs' -Recurse) +
        @(Get-Item "$root/pom.xml","$root/.mvn/wrapper/maven-wrapper.properties",'hardhat.config.ts','package-lock.json','contracts/ReceiptRegistry.sol','test/ReceiptRegistry.ts')
    $sources | Sort-Object FullName | ForEach-Object {
        [ordered]@{path=$_.FullName.Substring($root.Length + 1).Replace('\','/'); sha256=(Get-FileHash -LiteralPath $_.FullName).Hash}
    } | ConvertTo-Json | Set-Content -Encoding UTF8 "$output/source-files.json"
    & "$PSScriptRoot/Test-PostgresEvidence.ps1" -PostgresBin $PostgresBin -VerifyBlockchain -EvaluationDirectory $output -LiveDemoOnly:$LiveDemoOnly
    Write-Output "Completed: $output"
} finally {
    if ($node -and !$node.HasExited) { $node.Kill(); $node.WaitForExit() }
    foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name, $previous[$name]) }
    Pop-Location
}
