# Introduction-to-Blockchain-Technology-Practical-Assignment

[PostgreSQL setup and restart test](docs/step3/README.md)

[Step 4 setup and Groq request example](docs/step4/README-ru.md)

[Шаг 6. Экспорт и независимая проверка пакета](docs/step6/README-ru.md)

[Шаг 7. Веб-интерфейс и автоматическая регистрация квитанции](docs/step7/README-ru.md)

[Шаг 8. Итоговый отчёт, эксперименты и воспроизведение результатов](docs/step8/README-ru.md)

Proof-of-Prompt system: Verifiable AI Instructions 

## Step 5. Receipt registry

The registry accepts the 32-byte signed receipt digest defined in step 2.
Its immutable publisher can register a digest once. Anyone with access to
the node can query `contains(bytes32)`. Repeating a registration emits no additional event.

Run the following Hardhat commands from `blockchain/`. Start the node with
`npx hardhat node --network hardhatMainnet`. Choose a local account from its output.
Pass its public address as the `publisher` module parameter in a JSON file:

```json
{ "ReceiptRegistryModule": { "publisher": "<public address of local account>" } }
```

Deploy with `npx hardhat ignition deploy ignition/modules/ReceiptRegistry.ts --network localhost --parameters params.json`.
Use the address printed for `ReceiptRegistryModule#ReceiptRegistry` as the registry address.
If you restart the local node, deploy to the fresh chain before publishing receipts.

| Environment variable | Value |
| --- | --- |
| `PROOF_BLOCKCHAIN_RPC_URL` | HTTP endpoint of the local signing node, default `http://127.0.0.1:8545` |
| `PROOF_BLOCKCHAIN_CHAIN_ID` | Expected decimal chain ID, default `31337` |
| `PROOF_BLOCKCHAIN_REGISTRY_ADDRESS` | Address from the deployment in that chain |
| `PROOF_BLOCKCHAIN_PUBLISHER_ADDRESS` | Local account passed to the constructor. The node signs for this account. |

With the step 3 database settings, run the command from the Maven root in PowerShell.
Replace `<uuid>` with an existing accepted request ID:

```powershell
./mvnw.cmd '-Dspring-boot.run.main-class=ee.ut.proofofprompt.proof_of_prompt.blockchain.RegisterReceiptCommand' '-Dspring-boot.run.arguments=<uuid>' spring-boot:run
```

The command reports the chain, registry and signed receipt hash. A new publication
also reports the confirmed transaction hash, block and gas used. For a separate
read, set `PROOF_RECEIPT_HASH` to the printed digest (including `0x`) and run
`npx hardhat run scripts/check-receipt.ts --network localhost` from `blockchain/`.
