# Requirements and use-case evidence

The identifiers follow Task 3 of the supplied report. “Pass” describes the stated observation in the local prototype. The public Groq demonstration is a separate item under objective O3. Test names and outcomes are recorded in [the regression run](results/regression.json). Each measured request and each disclosure has an identifier in the [request](results/requests.jsonl) and [disclosure](results/disclosures.jsonl) data.

| Requirement | Method | Expected observation | Actual observation | Assessment |
| --- | --- | --- | --- | --- |
| FR1.1 | Submit the operator form in Edge | One text request obtains a request ID | The page displayed the UUID from the HTTP 201 response | Pass |
| FR1.2, FR1.3 | Inspect the stored request during an HTTP model call in PostgresModelWorkflowTest | Content, roles and order match the outgoing messages | The provider fixture received the stored system, developer and user entries in that order | Pass at the service boundary |
| FR1.4, FR1.5 | Browser success case and HTTP 429 integration case | Return the answer or a model failure | The page showed “Controlled local response”. The failure case retained the signed receipt and returned FAILED | Pass with controlled provider |
| FR2.1, FR2.2, FR2.3 | CoreTests with independent vectors, repeated inputs and leaf positions | Fresh 32-byte values, matching commitments and order-sensitive roots | Vectors matched. Repeated input generated different commitments in the freshness sample. All positions across tree sizes 1–65 passed the inclusion checks | Pass in tested cases |
| FR2.4 | Canonical signed-receipt fixture and field substitutions | Signature binds the ID, model, root and acceptance fields | The reference signature verified. Substitution of protected data failed verification | Pass |
| FR2.5 | Restart PostgreSQL and read in a fresh JVM | Restore the same receipt and disclosed bytes | The canonical signed bytes and hash matched the pre-restart values. The stored message yielded a working proof | Pass |
| FR3.1, FR3.2 | Submit through UC1 and inspect the registry and database | Registry receives the signed receipt hash and the request retains its transaction | The submission returned SUBMITTED. The downloaded package referred to the same transaction. The canonical event confirmed the digest | Pass |
| FR3.3 | Inject a pre-submission node failure | Report failure and retain its reason | The request returned FAILED for submission. The stored failure and explanation remained readable after restart | Pass in failure tests |
| FR3.4 | Disable automining, then verify mined cases and controlled confirmation depths | Distinguish pending inclusion, insufficient depth and confirmation | The real pending transaction yielded PENDING. At the configured depth the verifier returned VALID. The depth test also returned PENDING one block below its threshold | Pass |
| FR4.1, FR4.2, FR4.3 | Select a request, choose position 1 and download the browser attachment | One message, original random value, path, signed receipt and available reference | The independent verifier accepted the downloaded package and matched its reference to the transaction in the request outcome | Pass |
| FR4.4 | Request disclosure for missing position 99 | Reject the selection | The disclosure endpoint returned HTTP 404 | Pass |
| FR5.1, FR5.2 | Submit the investigator form, then exercise strict format tests | Accept the three inputs and reject malformed packages | The form accepted the package, independent expected UUID and trusted certificate. Duplicate, unknown, incorrectly typed and trailing fields failed | Pass |
| FR5.3, FR5.4, FR5.5 | Use a foreign key, changed signature, different expected UUID or unsupported status | Reject evidence that fails signature, identity or acceptance checks | The verifier returned INVALID. Independent checking stopped before the chain read for local failures | Pass |
| FR5.6 | Verify originals and individual message or proof substitutions | Accept authentic inclusion and detect a changed field | Every confirmed original passed. The altered-content, role, position, random-value and sibling-hash cases returned INVALID | Pass |
| FR5.7, FR5.8 | Substitute another real transaction and test canonical block, event and depth | Require the selected registry, signed digest, matching event and sufficient depth | Another receipt’s transaction returned INVALID. Pending and insufficient-depth cases returned PENDING | Pass |
| FR5.9, FR5.10, FR5.11 | Inspect verifier responses from browser, CLI and integration tests | One defined status, UTC check time and explanation | Observed VALID, INVALID, PENDING and ERROR. Responses carried a timestamp and reason | Pass |
| NFR1.1 | Query message-table privileges and review the local web access boundary | Private data is available only to authorised users | The application role had SELECT. A new role with no grants lacked SELECT. The loopback operator interface relies on access to the local account and has no per-user login | Partial for a shared host |
| NFR1.2 | Inspect register calldata and contract test | Application evidence occupies one bytes32 argument | The calldata matched the function selector followed by the signed-receipt digest. The indexed event contained the digest | Pass |
| NFR1.3 | Search exports for every unselected text and random value across the 39 size–position selections | Omit unselected texts and secrets | None occurred in the checked exports | Pass |
| NFR2.1, NFR2.2 | Independent encoding vectors and confirmed package matrix | Same canonical bytes and acceptance of matching originals | Fixed vectors matched and all 1,170 measured confirmed packages returned VALID | Pass |
| NFR2.3, NFR2.4, NFR2.5 | Change each protected field, the signature and the expected request ID separately | Each change should prevent VALID | All cases in those categories returned INVALID | Pass |
| NFR3.1, NFR3.2 | Inject model and blockchain failures, test rollback, then read evidence | Existing acceptance evidence survives either external failure | A provider error retained the original signed bytes. A registration failure retained the receipt. An interrupted or ambiguous send was recorded as UNKNOWN in the submission tests | Pass |
| NFR3.3, NFR3.4, NFR3.5 | Compare an altered package, missing reference, unreachable endpoint and pending transaction | Distinguish inconsistent, unavailable and incomplete evidence | Observed INVALID for contradiction, ERROR for missing/unavailable evidence and PENDING for insufficient confirmation | Pass |
| NFR4.1, NFR4.2, NFR4.3 | Inspect the browser outcomes and offline RPC result | Provide a reason alongside the result | The UI displayed the model outcome, submission outcome and verification explanation. The offline result identifies the unavailable RPC endpoint | Pass for observed cases |
| NFR4.4, NFR4.5 | Read the rendered interface and step 7 operator guide | Explain the receipt boundary and model-compliance limitation | Both describe acceptance separately from model execution and instruction following | Pass |
| NFR5.1, NFR5.2 | Disable automining before a normal request | Both model and submission outcomes become available before inclusion | The request returned its answer and transaction reference. Verification at that point returned PENDING | Pass |
| NFR5.3, NFR5.4 | Measure serialized bytes and local/full verification | Measurements across prompt sizes | Collected measurements for first, middle and last positions across all 15 configurations | Measured |
| NFR5.5, NFR5.8 | Time evidence, model and complete request separately | Isolate additional acceptance work and model duration | Recorded stage timers and paired differences against a local log. The controlled model has its own timer. The web demo records model HTTP round-trip time | Measured under stated conditions |
| NFR5.6, NFR5.7 | Read the mined receipt and verify the configured confirmation depth | Report observed confirmation time and actual transaction cost | Recorded elapsed time, gas used, effective gas price and fee for 450 measured registrations | Measured on Hardhat |
| NFR5.9, NFR5.10 | Rotate all three modes within each repetition | Compare request durations under comparable storage and model conditions | Same messages, PostgreSQL instance and model-delay rule in all three modes. Pairing uses size and repetition | Measured |

## Use cases

| Use case | Execution evidence | Outcome |
| --- | --- | --- |
| UC1 Submit a verifiable AI request | Operator submitted text through the browser | Received the signed receipt, model outcome and automatic submission result |
| UC2 Create prompt commitment | Canonical vectors and measured originals | Ordered roots and valid proofs |
| UC3 Issue signed receipt | Signature vectors and independent verification | Signed acceptance bound to request ID, model ID and root |
| UC4 Store private evidence | Transaction rollback and restart tests | Restored canonical receipt, message and random value |
| UC5 Record receipt hash on blockchain | UC1 real-registry integration and browser run | Automatic registration in the expected contract |
| UC6 Request model response | Production HTTP client against the local endpoint, including provider errors | Captured model output or reported failure. A new hosted Groq sample remains a separate demonstration |
| UC7 Generate a selective disclosure package | Browser lookup, position selection and download | Exported one selected message with its proof |
| UC8 Verify disclosed evidence | Browser and standalone CLI with PostgreSQL stopped | Confirmed original accepted, altered text rejected |
| UC9 Verify signed receipt | Wrong key, changed signature, identity and status | Returned INVALID |
| UC10 Verify message inclusion proof | Independent changes to the selected leaf and sibling path | Returned INVALID |
| UC11 Check blockchain record and confirmation | Real registry, pending transaction, wrong transaction and offline RPC | Reported a result consistent with the available evidence |

The [database privileges](results/database-access.json), [restart results](results/restart.json), [offline RPC result](results/unavailable-rpc.json), [contract test](results/contract-test.txt) and [mutation observations](results/checks.jsonl) provide the underlying records.
