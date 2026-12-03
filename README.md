# Proof-of-Prompt

Proof-of-Prompt lets an investigator check whether a particular instruction was part of the ordered input accepted by an AI service. For example, an operator can disclose the user’s question and prove its position in a request while keeping the system instructions private.

The operator submits text through a local web page. The service assembles the final messages, signs an acceptance receipt and saves the evidence in PostgreSQL. It then calls the Groq model and submits the receipt hash to a blockchain registry in parallel. The page shows the model outcome and the submission outcome separately. A model failure leaves the acceptance receipt available. The receipt attests to what the service accepted. Model understanding and compliance are outside its scope.

## Implementation and evidence format

| Layer | Implementation |
| --- | --- |
| Application | Java 21, Spring Boot 4.1.2, Spring MVC, Jackson and the included Maven Wrapper. Both the operator and the independent investigator use HTML forms and plain JavaScript. |
| Model and storage | Java HttpClient sends ordered messages to the Groq chat API. Spring JDBC stores the messages, random values, receipt, execution outcome and available transaction reference in PostgreSQL 18. |
| Blockchain | A Solidity 0.8.34 contract runs on a local Ethereum-compatible Hardhat 3 network. Hardhat Ignition deploys the registry. The Java application communicates with the node through Ethereum JSON-RPC. |
| Verification | The investigator supplies a disclosure package, an independently obtained request UUID and the signer’s trusted public certificate or key. The verifier reads the configured chain and registry. It runs without a PostgreSQL connection. |

**Message commitment.** The service assigns each message a zero-based position and generates 32 fresh secret bytes using Java’s *SecureRandom*. The v1 message encoding is compact, fixed-schema canonical JSON in UTF-8 without a BOM or trailing newline. Keys appear in the order *content, position, protocolVersion, randomValue, role*. The random value is 64 lowercase hexadecimal digits. The encoder preserves whitespace, line endings and Unicode normalization form in message content.

```text
Message commitment = SHA-256(0x00 || canonical message bytes)
Internal node      = SHA-256(0x01 || 32-byte left hash || 32-byte right hash)
Registry digest    = SHA-256(0x02 || canonical signed receipt bytes)
```

Each prefix is one byte and || denotes concatenation. The ordered Merkle tree follows the split rule of RFC 9162. A single leaf is its own root. For a larger tree, the left subtree contains the largest power of two strictly smaller than the leaf count. A disclosure includes the selected message, its original random value and the sibling hashes with their left/right positions. This lets the investigator reconstruct the root in at most ⌈log₂ n⌉ steps for n messages.

**Signed receipt.** Ed25519 signs the canonical UTF-8 receipt body, binding the request UUID, Merkle root, message count, model ID, acceptance status, receipt ID, UTC acceptance time, protocol version and signing-key ID. The complete receipt contains the signature in padded standard Base64. The contract accepts its digest as one bytes32 argument from the configured publisher and emits a registration event. Message text and secrets stay off-chain.

**Verification result.** The verifier checks the package format, signature, expected request, acceptance status and inclusion proof. It also checks the transaction destination and input, registration event, canonical block and confirmation depth. Each result includes a UTC check time and an explanation.

| Status | Meaning |
| --- | --- |
| VALID | All checks passed and the registration reached the required confirmation depth. |
| INVALID | A check found inconsistent evidence, such as a changed message or a different request ID. |
| PENDING | The matching transaction is waiting for inclusion or more confirmations. |
| ERROR | Verification could not finish, for example because the RPC endpoint was unreachable or the package lacked a transaction reference. |

## First run on Windows

Install Git, JDK 21 (including **java** and **keytool** on PATH), Node.js 24 with npm, and PostgreSQL 18 with its server and command-line tools. During PostgreSQL installation, initialise a local cluster on port 5432 and keep the password for the **postgres** administrator. Obtain a Groq API key with access to the configured model. The default model ID is **openai/gpt-oss-20b**. The first build needs internet access to download dependencies and the Solidity compiler.

### 1. Clone and initialise the database

Open PowerShell in the directory where you want the checkout. If you already downloaded the repository, open PowerShell in its root and start with the PostgreSQL commands.

```powershell
git clone https://github.com/nikstormCh/Introduction-to-Blockchain-Technology-Practical-Assignment.git
Set-Location .\Introduction-to-Blockchain-Technology-Practical-Assignment
```

```powershell
$pg = 'C:\Program Files\PostgreSQL\18\bin'
& "$pg\pg_isready.exe" -h 127.0.0.1 -p 5432
```

Wait for **accepting connections**. If the check reports **no response**, start your installed PostgreSQL service from Windows Services. For a manually managed cluster, start that existing cluster with pg_ctl. On a fresh installation, run the following command once:

```powershell
.\scripts\Initialize-EvidenceDatabase.ps1 -PostgresBin $pg
```

The script creates the **proof_of_prompt** database, installs the schema including the blockchain tables, and creates the **proof_of_prompt_app** login. At a password prompt for **postgres**, enter the administrator password. At the new-password prompt for **proof_of_prompt_app**, choose and confirm a separate application password. You will use that password when starting the operator.

### 2. Start the blockchain in the first terminal

From the repository root:

```powershell
Set-Location .\blockchain
npm.cmd ci
if ($LASTEXITCODE -ne 0) { throw 'Blockchain dependency installation failed.' }
npx.cmd hardhat node --network hardhatMainnet --hostname 127.0.0.1 --port 8545
```

Keep this terminal open. The node serves chain ID **31337** at http://127.0.0.1:8545. The commands below use the first standard Hardhat account as the registry publisher. The local node signs transactions for that account.

### 3. Deploy the registry and start the operator in a second terminal

Open a second PowerShell window **in the repository root** and run:

```powershell
Set-Location .\blockchain
$env:PROOF_BLOCKCHAIN_RPC_URL = 'http://127.0.0.1:8545'
$env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
$paramsFile = '..\docs\step6\receipt-registry-parameters.json'
$params = Get-Content -Raw $paramsFile | ConvertFrom-Json
$env:PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS = $params.ReceiptRegistryModule.publisher
$deploymentId = 'local-' + [guid]::NewGuid().ToString('N')

npx.cmd hardhat ignition deploy ignition/modules/ReceiptRegistry.ts --network localhost --parameters $paramsFile --deployment-id $deploymentId
if ($LASTEXITCODE -ne 0) { throw 'Registry deployment failed.' }
$addresses = Get-Content -Raw "ignition/deployments/$deploymentId/deployed_addresses.json" | ConvertFrom-Json
$env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS = $addresses.'ReceiptRegistryModule#ReceiptRegistry'
Write-Output "Registry address: $env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS"
Set-Location ..
```

Keep the printed registry address for the investigator. In **the same terminal**, start the operator and create its receipt-signing key on first use:

```powershell
.\scripts\Start-RequestWorkflow.ps1 -CreateSigningKey
```

The launcher prompts for three secrets in order:

1. **Receipt signing keystore password** — choose a new password of at least six characters and keep it for later starts and certificate export. The launcher creates an Ed25519 key under alias **receipt-signer** in **%LOCALAPPDATA%\ProofOfPrompt\receipt-signer.p12**.
2. **Application database password** — enter the password you chose for **proof_of_prompt_app** in step 1.
3. **Groq API key** — enter the key for the model call.

If the signing file already exists, start with **.\scripts\Start-RequestWorkflow.ps1** and enter its existing password. Both launch modes use the same public blockchain settings. To select a different Groq model, set **PROOF_MODEL_ID** in this terminal before starting the launcher.

### 4. Submit a request and download one disclosure

Open http://127.0.0.1:8080 after Spring Boot starts. Under **Submit request**, enter a short question and submit it. Copy the request ID from the result. A successful model call shows **SUCCEEDED** and the answer. A successful blockchain submission shows **SUBMITTED** and a transaction hash. Confirmation is checked during verification.

Under **Disclose a message**, load the request by ID, choose the **USER** message and select **Download JSON package**.

### 5. Verify the package independently

Open a third PowerShell window **in the repository root**. Export the public certificate and enter the keystore password when prompted. Keep the private .p12 file with the operator.

```powershell
$keystore = Join-Path $env:LOCALAPPDATA 'ProofOfPrompt\receipt-signer.p12'
$certificate = Join-Path $PWD 'target\receipt-signer-public.pem'
keytool -exportcert -rfc -alias receipt-signer -keystore $keystore -file $certificate
if ($LASTEXITCODE -ne 0) { throw 'Certificate export failed.' }
$env:PROOF_BLOCKCHAIN_REGISTRY_ADDRESS = Read-Host 'Paste the registry address printed during deployment'
$env:PROOF_BLOCKCHAIN_RPC_URL = 'http://127.0.0.1:8545'
$env:PROOF_BLOCKCHAIN_CHAIN_ID = '31337'
$env:PROOF_BLOCKCHAIN_CONFIRMATIONS = '1'
.\scripts\Start-Investigator.ps1
```

Open http://127.0.0.1:8081. Select the downloaded JSON, enter the request ID from the operator’s submission result, select **target\receipt-signer-public.pem**, and click **Verify package**. With the original package, trusted certificate and one confirmed registration, the expected result is **VALID**. To see the integrity check, change the selected message’s content in a copy of the JSON and verify that copy with the same ID and certificate. The expected result is **INVALID**.

### Later starts and existing databases

PostgreSQL retains the evidence between starts. Reuse the same signing file. While the same Hardhat node is running, reuse the publisher and registry addresses from its deployment and run **.\scripts\Start-RequestWorkflow.ps1**. A new PowerShell window needs the public settings again. Restarting the local Hardhat node creates a fresh chain history. Deploy the registry again for new requests. Earlier transaction references require their original chain history.

For an existing database already migrated through step 6, run the following migration as **postgres** if step 7 has not yet been applied. It creates the submission-status table and backfills previously recorded transaction references. Step 8 and the English interface update require no further database migration.

```powershell
$pg = 'C:\Program Files\PostgreSQL\18\bin'
& "$pg\psql.exe" -X -W -h 127.0.0.1 -p 5432 -U postgres -d proof_of_prompt -v ON_ERROR_STOP=1 -v app_role=proof_of_prompt_app -f .\src\main\resources\db\step7-blockchain-submissions.sql
```
