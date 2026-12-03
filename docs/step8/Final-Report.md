# Proof-of-Prompt: Verifiable AI Instructions

Nikita Chernov   
MSc Software Engineering   
University of Tartu   
Tartu, Estonia   
nikita.chernov@ut.ee 

Introduction to Blockchain Technology: Practical Assignment LTAT.05.027

## **Introduction**

This project, Proof-of-Prompt: Verifiable AI Instructions, looks at how to check what instructions an AI service received without making the whole prompt public. The idea is to combine large language models (LLMs), hashing, digital signatures and a blockchain record. If there is a disagreement later, these records could help someone check whether a particular instruction was included in a request and acknowledged by the service. The prototype tests how much evidence a service can provide and what overhead that evidence adds.

An LLM request can contain more than the message typed by a user. It may also include system instructions, developer instructions and extra context. The role and order of these messages matter, so saving only the last user message would leave out part of the request. In this project, the prompt is recorded as an ordered set of messages, along with information about the request. The record covers what is visible at the input to the AI service.

### **Related concepts**

A cryptographic hash maps data to a fixed-length digest. SHA-256, specified in the Secure Hash Standard, is one suitable building block for detecting changes to recorded data \[1\]. A hash alone is not encryption: a predictable instruction could be guessed and hashed for comparison. To make guessing harder, the system adds a new secret random value to each message before hashing it. These randomized commitments allow later verification while making guesses about undisclosed messages harder.  
A Merkle tree combines individual hashes into a single root. An inclusion proof allows someone to prove that one item belongs to the recorded set without sharing all the other items \[2\]. Applied here, a message commitment also binds its role and position. An investigator can then receive one disputed message, its random value and an inclusion proof, without receiving the remaining messages. This would show that the message was included, but it would not show what the hidden messages said or how they affected the model.   
The AI service uses a digital signature to sign a receipt for the request.  The service submits a hash of this receipt to the registry. This provides evidence that the record existed by the time it was included in the chain. Blockchain timestamping uses linked hashes and agreement between network participants \[3\]. There are still limits: the block timestamp is not the exact time the AI received the request, and the blockchain cannot check whether the service is telling the truth. 

### **Meaning of receipt**

In this project, “received” means that the controlled AI service accepted the request at its input, ready to pass it to the model. The receipt connects the prompt commitment to a unique request ID, the stated model ID and a receipt status. Checking it can show which key signed the record and whether it was changed. We still have to trust the receiving service and its signing key. It does not prove that the model ran the request, understood it or followed it. Stronger evidence about execution would need additional work, such as hardware-backed attestation. Remote attestation research also separates evidence from the decision about whether to trust it \[4\].

## **Motivation and Research Objectives**

### **Problem statement**

If an AI agent produces a result that causes a dispute, it may be difficult to agree on what it was told to do. For example, a company might say its customer-service agent was instructed to ask for approval before issuing a refund. An investigator might question whether that instruction was actually in the request. A screenshot or an editable log would not be enough on its own to connect that instruction to what the service received.

One option would be to publish the full prompt, but this could expose personal information or private business instructions. Keeping everything private creates a different problem: the investigator has to rely on the operator’s explanation. The problem this project addresses is how to check a specific instruction and the service’s receipt of it while sharing only the information needed. The system also needs to make clear which parts of the evidence still depend on trust.

### **Motivation**

I chose this topic because checking what an AI was told seems like a useful starting point when something goes wrong. An instruction could have been missing, changed before it reached the service, or received but not followed by the model. These are different problems. A record of the request cannot explain everything, but it could help users and developers work out where to investigate next.

Using a blockchain would put a record outside the operator’s own database, making it harder for the operator to change the history later. This depends on the blockchain’s security and on waiting for sufficient confirmation. It also adds transaction fees, confirmation delays and public metadata. The evaluation compares these costs with retaining signed receipts locally.

### **Research aim and scope**

The project aim is to design, implement and evaluate a prototype that binds structured AI instructions to signed service receipts and blockchain evidence, while supporting selective disclosure. The central research question is: to what extent can this combination support verifiable instruction receipts with limited disclosure and practical processing overhead?

The prototype covers text requests at one controlled service input. It captures the final ordered messages, retains private evidence off-chain and submits the receipt digest to a local Hardhat registry. The external model interface uses Groq. The evaluation uses a controlled endpoint for repeated experiments and provides a separate credentialed hosted-model demonstration.

The threat model includes later record alteration, forged receipts, replayed evidence and substitution of disclosed messages. It assumes an uncompromised receiving service and signing key at receipt creation. A dishonest service can attest to an event that never occurred, and instructions added inside an external model provider are outside the observed boundary. The prototype will not establish the completeness of all historical requests, prove model compliance, or implement general zero-knowledge proofs.

### **Research objectives**

The following objectives define the intended work and the evidence by which its success will be assessed.  
**O1 Define what the evidence proves.** Decide which messages and request details to record, who is responsible for each step, and what the receipt statuses mean. Explain which questions the evidence can answer and where trust in the service is still needed.

**O2 Create prompt commitments.** Use a consistent way to encode messages, add random values and build ordered Merkle proofs. Check that the original evidence passes verification and that changes to the message text, role, position or random value are rejected.

**O3 Add signed receipts to the AI service.** Link each receipt to the prompt commitment, a unique request and the stated model. Demonstrate this with a real model request. Test invalid signatures, mismatched request IDs and attempts to use a receipt for a different request. Keep the receipt of an input separate from whether the model call succeeds.

**O4 Record and verify blockchain evidence.** Store a hash of the receipt on the blockchain and build a verifier to check the signature, message proof and blockchain inclusion. Show whether a record is still waiting for confirmation or has been confirmed. Demonstrate that one message can be checked without revealing the others or their random values.

**O5 Test security and performance.** Report how often valid and deliberately changed evidence is accepted or rejected in the tests. Measure proof size, verification time, extra request latency, blockchain confirmation time and transaction cost for different prompt sizes. Compare the results with ordinary local logs and signed receipts without a blockchain. Measure model response time separately from the time spent creating and checking evidence.

The main contribution is a working prototype that brings these existing techniques together for AI instruction records. The evaluation should show what it can prove, what it cannot prove and how much overhead it adds. The project does not aim to invent a new cryptographic method.

## **References**

\[1\] National Institute of Standards and Technology. (2015). Secure Hash Standard (SHS). FIPS PUB 180-4. https\://doi.org/10.6028/NIST.FIPS.180-4  
\[2\] Laurie, B., Messeri, E., & Stradling, R. (2021). Certificate Transparency Version 2.0. RFC 9162\. https\://doi.org/10.17487/RFC9162  
\[3\] Nakamoto, S. (2008). Bitcoin: A Peer-to-Peer Electronic Cash System. https\://bitcoin.org/bitcoin.pdf  
\[4\] Birkholz, H., Thaler, D., Richardson, M., Smith, N., & Pan, W. (2023). Remote ATtestation procedureS (RATS) Architecture. RFC 9334\. https\://doi.org/10.17487/RFC9334

## **UML diagrams**

### **Use case diagram**

The use case diagram shows how the AI operator and investigator use the system and where the external model service and blockchain take part. It covers submitting a request, creating evidence, preparing a disclosure package and checking that evidence later. These functions support the project’s aim of checking a particular instruction without publishing the whole prompt.

![Use case diagram](figures/use-cases.png)

Small commentary: A signed receipt confirms acceptance of the request at the controlled AI service input. It does not prove that the model executed, understood, or followed the instructions. Model execution may subsequently fail, and blockchain confirmation may still be pending.  
The «include» relationships describe required parts of a use case, not their execution order. Blockchain confirmation does not need to finish before the model responds.

### **Class diagram**

The class diagram shows the main information the prototype retains and how the different records are connected. It links an ordered set of messages to a signed receipt, a blockchain record and the evidence needed to disclose one message. This structure allows an investigator to connect a selected instruction to the recorded request while the remaining messages stay private.

![Conceptual class diagram](figures/classes.png)

### Small commentary:

*Design constraints:*

An accepted request has exactly one signed receipt.

Private request messages, random values, and supporting evidence are retained in protected off-chain storage. Only the receipt hash is submitted to the blockchain.

The receipt acknowledges input acceptance independently of whether the model call succeeds.

Verification checks the receipt signature against a trusted public key, the expected request identity, the message inclusion proof, and the blockchain record and confirmation. A public key supplied with an untrusted evidence package is not automatically trusted.

*Modelling assumptions:*

Each disclosure package contains one selected message’s content, role, position, and random value, together with its inclusion proof and supporting receipt. Other messages and their random values are excluded.

The prototype tracks at most one blockchain anchoring transaction per receipt. A receipt may exist before blockchain submission, and a pending transaction may not yet have a block number or timestamp.

*Allowed attribute values:*

| Attribute | Allowed values |
| :---- | :---- |
| PromptMessage.role and DisclosurePackage.disclosedRole | SYSTEM, DEVELOPER, USER, ASSISTANT |
| AIRequest.executionStatus | NOT\_STARTED, SUCCEEDED, FAILED |
| SignedReceipt.receiptStatus | ACCEPTED |
| BlockchainRecord.confirmationStatus (conceptual diagram) | PENDING, CONFIRMED, FAILED |
| VerificationResult.status | VALID, INVALID, PENDING, ERROR |
| Entries in MerkleProof.siblingPositions | LEFT, RIGHT |

The implementation stores submission progress as NOT_STARTED, SUBMITTING, SUBMITTED, FAILED or UNKNOWN. The investigator derives confirmation from the chain at check time. PENDING means blockchain inclusion or sufficient confirmation is still pending. ERROR means verification could not be completed, for example because the blockchain could not be queried or no usable anchor reference was available.

### **Activity diagrams**

Activity diagram 1 \- Submit a verifiable AI request

This diagram shows what happens when the operator submits an AI request. The service creates message commitments and a signed receipt, stores the private evidence, and then carries out the model call and blockchain submission as separate branches. The workflow keeps evidence of input acceptance separate from whether the model call or blockchain submission succeeds.

![Submit a verifiable request](figures/submit.png)

Activity diagram 2 \- Generate a selective disclosure package 

This diagram shows how the operator can prepare evidence about one message from a recorded request. The service checks that the required evidence is available, builds an inclusion proof and combines it with the selected message and supporting receipt. This allows a disputed instruction to be shared for verification without revealing the other messages or their random values.

![Generate a disclosure](figures/disclose.png)

Activity diagram 3 \- Verify disclosed evidence

This diagram shows how the application checks the evidence supplied by an investigator. It checks the signed receipt, request identity and message inclusion proof before examining the blockchain record and confirmation status. The result distinguishes valid evidence from failed checks, pending confirmation and cases where verification cannot be completed.

![Verify a disclosure](figures/verify.png)

### Small commentary:

Activity diagram 1 \- Submit a verifiable AI request  
The acceptance receipt remains valid even if the model call or blockchain submission fails.  
The join waits for the model outcome and blockchain submission outcome, not blockchain confirmation. Confirmation is checked separately during verification.  
Activity diagram 2 \- Generate a selective disclosure package  
The package contains one selected message and its random value. Other message contents and random values remain private.  
A disclosure package can be generated before blockchain confirmation. A blockchain reference is included if available; confirmation is checked during verification.  
Activity diagram 3 \- Verify disclosed evidence  
VALID means the disclosed instruction is supported by the signed receipt and confirmed blockchain evidence. It does not prove that the model executed, understood, or followed the instruction.  
“Proof-of-Prompt application” represents the existing verification behaviour. It is an activity partition, not an additional class.

### **KAOS Goal diagram**

The KAOS goal model connects the project’s overall aim to the requirements and responsibilities needed to achieve it. It divides verifiable instruction receipts into supporting goals for recording accepted requests, limiting disclosure, anchoring receipts on the blockchain and reporting verification results. It also separates responsibilities within the application from expectations placed on the operator, investigator and blockchain network.

![Goal model](figures/goals.png)

Small commentary:  
*Scope and trust assumptions:*  
Evidence covers the final structured request accepted at the controlled service input. The receiving service and its signing key are assumed uncompromised at receipt creation. Blockchain evidence depends on network security and sufficient confirmation. Verification does not prove model execution, understanding, or compliance.  
*Clarifications for particular goals:*  
**R2**: Acceptance is recorded independently of model execution success.  
**R4**: Disclosure-package generation requires the selected message and supporting stored evidence to be available. Otherwise, the application reports that disclosure cannot be generated.  
**E3**: Blockchain recording is an expectation of an external agent, subject to the network’s operating conditions. It does not guarantee immediate submission success or confirmation.  
**R6-R7**: Verification applies the checks relevant to the reached stage. A failed earlier check can end verification without running later checks, as shown in Activity Diagram 3\.  
*Legend:*  
Thin parallelogram: goal or expectation (E). Thick parallelogram: requirement (R). Hexagon: agent. Circle: AND refinement. Plain agent link: responsibility. Refinement arrows point toward the parent goal and do not represent execution order.  

## **Specification**

| Element | Implementation technology | Role in the prototype |
| :---- | :---- | :---- |
| Main programming language | **Java 21** | Implement request processing, evidence creation, disclosure, and verification. |
| Backend framework | **Spring Boot with Spring Web** | Provide the application’s HTTP endpoints and run the backend using an embedded server. |
| Build and dependency management | **Maven** | Manage libraries, build the application, and run tests. |
| User interface | **HTML and plain JavaScript** | Provide simple request, disclosure, and verification forms, served by the backend. |
| Database | **PostgreSQL running locally** | Persist requests, ordered messages, secret random values, signed receipts, model outcomes, and blockchain transaction references in protected off-chain storage across application and database restarts. |
| Database language and access | **SQL with Spring JDBC and the PostgreSQL JDBC driver** | Create and access relational tables, enforce record relationships, and use transactions to save related evidence consistently. |
| Hashing | **SHA-256 through Java’s `MessageDigest`** | Calculate message commitments, Merkle hashes, and receipt hashes. |
| Random values | **Java’s `SecureRandom`** | Generate fresh secret random values for messages. |
| Receipt signatures | **Ed25519 through Java’s `Signature` and `KeyPairGenerator`** | Sign receipts and verify them using a trusted public key. |
| Merkle tree | **Small Java implementation** | Build the ordered tree and generate and verify inclusion proofs. |
| JSON processing | **Jackson, integrated with Spring Boot** | Read and write requests, receipts, and disclosure packages. |
| LLM connection | **Java’s `HttpClient` and one existing LLM API** | Send the structured messages to a real model and receive its response. |
| Blockchain platform | **Local Ethereum-compatible network run by Hardhat** | Process receipt-hash transactions and provide blockchain records. |
| Smart-contract language | **Solidity** | Implement the receipt-hash registry. |
| Java–blockchain connection | **Java HttpClient and Ethereum JSON-RPC** | Submit receipt hashes and read transactions, events, and canonical blocks. The evaluation runner deploys the compiled contract. |
| Blockchain tooling | **Hardhat, Node.js, and npm** | Compile the Solidity contract and run the local development network. |
| Testing | **JUnit through Spring Boot’s test support** | Test commitments, receipts, disclosure, verification, and failure handling. |
| Performance measurements | **`System.nanoTime()` and transaction information** | Measure processing durations, proof size, confirmation time, and gas usage. |
| Version control | **Git** | Track code and configuration. |

## Protocol specification and requirements

### Source repository 

[https\://github.com/nikstormCh/Introduction-to-Blockchain-Technology-Practical-Assignment](https://github.com/nikstormCh/Introduction-to-Blockchain-Technology-Practical-Assignment)

## **Proof-of-Prompt v1 Specification for Message Encoding, Commitments, and Merkle Trees**

### **1\. Purpose and scope**

The Proof-of-Prompt cryptographic core commits to an ordered list of text messages and allows a verifier to check the inclusion of one selected message without disclosing the contents of the other messages.

The committed data represents the final structured request at the controlled service input. Any intended transformations of message content, roles, or ordering must be completed before commitments are created.

At this stage, successful verification establishes that the disclosed message is consistent with a previously fixed Merkle root. It does not independently establish the receiving service’s identity, the time of acceptance, or whether the language model followed the instruction. The signed receipt binds the root to the service’s statement of acceptance for a particular request.

### **2\. Request and message structure**

A request is a non-empty ordered list of messages. Positions are assigned sequentially, starting from zero: `0, 1, …, n−1`, where `n` is the number of messages.

Each message corresponds to one tree leaf and one unit of disclosure. A message may contain multiple sentences or paragraphs. Selective disclosure of fragments within an individual message is outside the scope of version 1\.

The following fields are included in a message commitment:

| Field | Type and rule |
| ----- | ----- |
| `protocolVersion` | Integer `1`, identifying the evidence construction rules |
| `position` | Non-negative integer; must be less than the message count during inclusion verification |
| `role` | One of `SYSTEM`, `DEVELOPER`, `USER`, or `ASSISTANT` |
| `content` | Message text represented as a valid Unicode string |
| `randomValue` | A separate 32-byte random secret represented by 64 lowercase hexadecimal characters |

Role values are case-sensitive. Empty `content` strings are permitted by the cryptographic core. Null values and strings containing unpaired Unicode surrogates are rejected.

The implementation represents positions and message counts using Java `int`. Practical input-size limits are defined separately from the cryptographic format.

`commitmentHash` is a computed result and is not included in its own input. The request identifier `requestId`, model identifier `modelId`, and acceptance time are also excluded from individual message commitments. Their association with the root is provided by the signed receipt.

Each new service request produces a separate request snapshot. Fresh random secrets are generated even when message contents repeat those of an earlier request.

### **3\. Canonical encoding**

Before hashing, the message object is converted to canonical JSON and then encoded as UTF-8. The resulting byte sequence is denoted by `C(messageData)`.

The encoding follows RFC 8785 for the fixed five-field schema. The current implementation is a specialized message encoder, not a general-purpose canonicalizer for arbitrary JSON.

The encoding rules are:

* Keys appear in the order `content`, `position`, `protocolVersion`, `randomValue`, `role`.  
* No additional whitespace or line breaks are inserted between JSON tokens.  
* Integers use decimal notation without leading zeros or a leading `+`.  
* Quotation marks and backslashes within strings are escaped.  
* Control characters use `\b`, `\t`, `\n`, `\f`, `\r`, or `\u00xx` with lowercase hexadecimal digits.  
* Other valid characters are preserved.  
* The resulting string is encoded as UTF-8 without a byte-order mark or an appended trailing newline.

The `content` value is neither trimmed nor normalized. Letter case, whitespace, original line endings, and Unicode character sequences are preserved. For example, otherwise identical texts containing LF and CRLF line endings may produce different commitments.

The commitment covers message field values in their canonical representation. The formatting of the original transport JSON, HTTP headers, and the original order of HTTP request JSON keys are not committed as transport bytes.

### **4\. Random secret generation**

A fresh 32-byte random secret is generated for each message using `SecureRandom.nextBytes()`. A single shared secret is not used for the entire request.

The secret is encoded as 64 lowercase hexadecimal characters without a `0x` prefix and stored in `randomValue`.

Hexadecimal encoding is a reversible representation of bytes, not encryption. The secret must remain private until the corresponding message is disclosed.

An independent, unpredictable secret makes it harder to test guesses about short undisclosed messages against their commitments. This protection depends on appropriate random generation and continued secrecy of the random value.

Subsequent disclosure requires the original secret. Generating a new random value does not reproduce the original commitment.

### **5\. Message commitment calculation**

The commitment of a message is calculated as:

```
Commitment(messageData) = SHA256(0x00 || C(messageData))
```

Where:

* `SHA256` produces a 32-byte digest;  
* `||` denotes byte concatenation;  
* `0x00` is a single byte with value zero;  
* `C(messageData)` is the canonical UTF-8 encoding of the message object.

Within canonical JSON, the secret remains a hexadecimal string. It is not replaced with raw secret bytes after serialization.

The resulting commitment is stored and represented externally as 64 lowercase hexadecimal characters without a `0x` prefix.

The version, position, role, content, and secret are jointly bound by the commitment. Modifying any of these fields changes the SHA-256 input and should be detected when checking against the original root, subject to the underlying cryptographic assumptions.

A commitment is a hash, not an encrypted copy of the message.

### **6\. Merkle tree construction**

The tree leaves are the previously calculated message commitments:

```
C0, C1, …, Cn−1
```

Their order matches the message order. Neither leaves nor child-hash pairs are sorted.

An internal node is calculated as:

```
Node(left, right) = SHA256(0x01 || left || right)
```

Here, `left` and `right` are the raw 32-byte hashes. If stored as hexadecimal strings, they are decoded into bytes before hashing.

The prefixes `0x00` and `0x01` provide domain separation: the former identifies message-leaf hashing, while the latter identifies internal-node hashing.

The tree shape follows the rule in RFC 9162:

* An empty message list is rejected.  
* For one message, the root equals its commitment.  
* For `n > 1`, let `k` be the largest power of two strictly smaller than `n`.  
* The left subtree contains the first `k` leaves; the right subtree contains the remaining `n−k` leaves.  
* The subtree roots are combined using `Node`.

For example:

```
Three messages:
Root = Node(Node(C0, C1), C2)

Four messages:
Root = Node(Node(C0, C1), Node(C2, C3))
```

The final leaf is not duplicated when the number of messages is odd. An existing commitment is also not hashed again as a new leaf when inserted into the tree.

### **7\. Inclusion proof and disclosure**

A `MerkleProof` is an ordered list of steps from the selected leaf toward the root.

Each `ProofStep` contains:

| Field | Meaning |
| ----- | ----- |
| `hash` | The sibling node’s hash, represented by 64 lowercase hexadecimal characters |
| `side` | The sibling’s position relative to the current node: `LEFT` or `RIGHT` |

For a single-message tree, the proof is an empty list.

A `Disclosure` contains the selected `PromptMessage` and its `MerkleProof`. Other messages and their random secrets are excluded. The proof itself does not contain the expected root; the verifier receives that value separately.

For seven messages:

```
P01  = Node(C0, C1)
P23  = Node(C2, C3)
P45  = Node(C4, C5)
P03  = Node(P01, P23)
P46  = Node(P45, C6)
Root = Node(P03, P46)
```

The proof for position `4` consists of:

```
(C5, RIGHT)
(C6, RIGHT)
(P03, LEFT)
```

This path allows the verifier to calculate the root without obtaining the contents of messages at positions `0`, `1`, `2`, `3`, `5`, and `6`.

### **8\. Inclusion verification**

The verifier receives:

* the disclosed message, including its original secret;  
* the Merkle proof;  
* the expected root, `expectedRoot`;  
* the expected message count, `expectedCount`.

The expected root and count must come from previously fixed, trusted context. The full verifier obtains both from the verified signed receipt.

Verification proceeds as follows:

1. Validate the protocol version, message fields, hash formats, positive message count, and position bounds.  
2. Determine the expected sequence of sibling directions from the position and message count.  
3. Check the exact number of proof steps and their directions.  
4. Independently recalculate the message commitment from the disclosed fields.  
5. Process each proof step:

```
If side = LEFT:
    current = Node(siblingHash, current)

If side = RIGHT:
    current = Node(current, siblingHash)
```

6.   
   Compare the resulting hash with `expectedRoot`.

Verification succeeds only if all required checks pass and the roots match.

The original tree is not modified during verification. The full tree is not rebuilt: only the path from the presented message to the root is recalculated using the supplied sibling hashes.

Invalid fields are rejected when typed objects are constructed. The inclusion verification method returns `false` when the proof is inconsistent. An environmental failure, such as an unavailable required cryptographic algorithm, must not be interpreted as established message forgery.

A single proof does not always independently establish the number of leaves inside hidden subtrees. Consequently, checking the path shape does not replace authentication of `messageCount`; that value must be bound to the root by the signed receipt.

### **9\. Implementation mapping**

The implementation consists of the following components:

| Component | Responsibility |
| ----- | ----- |
| `InputMessage` | Original role and content |
| `PromptMessage`, `MessageRole` | Committed message fields and supported roles |
| `CommitmentService` | Position assignment and secret generation |
| `CanonicalMessage` | Canonical message encoding |
| `Hashing` | Commitment and internal-node hash calculation |
| `CommittedRequest` | Immutable message list and its corresponding tree |
| `MerkleTree`, `MerkleNode` | Tree construction, proof generation, and verification |
| `MerkleProof`, `ProofStep`, `SiblingSide` | Inclusion-proof representation |
| `Disclosure` | Selected message and its proof |

`CommittedRequest` retains a copy of the message list, calculates each message commitment in order, and constructs the tree from the resulting hash list. The in-memory snapshot keeps the original message contents and secrets separately from the tree nodes. The evidence repository persists them in PostgreSQL under the application role. The prototype applies no application-level encryption to those columns.

### **10\. Correctness checks**

The automated checks cover:

* comparison of canonical bytes, commitments, internal nodes, and roots against fixed reference values;  
* every message position in trees containing between 1 and 65 messages;  
* detection of modified content, roles, positions, and secrets;  
* rejection of altered sibling hashes, incorrect directions, and additional, missing, or reordered proof steps;  
* malformed formats, unsupported protocol versions, and invalid Unicode;  
* preservation of whitespace, line endings, and Unicode sequences;  
* fresh secret generation when a request is committed again;  
* immutability of message and proof-step lists.

The stage completion criterion is that an original message passes verification against the original root, while a modified message presented with the original proof fails that verification.

### **11\. Stage limitations**

The current mechanism establishes inclusion of a selected message in a set associated with a given root. It does not prove that the model followed the instruction, that hidden messages contained no conflicting instructions, or that the service’s acceptance statement is trustworthy without additional trust mechanisms.

The complete verifier additionally checks the signed receipt, expected request and blockchain registration before it returns VALID.

Technical references: [RFC 8785 — JSON Canonicalization Scheme](https://www.rfc-editor.org/rfc/rfc8785.html) and [RFC 9162, Section 2.1 — Merkle Trees](https://www.rfc-editor.org/rfc/rfc9162.html#section-2.1).

## **Functional and non-functional requirements**

The identifiers below are used in the requirements evaluation.

### **Functional requirements**

FR1 \- Submit and process structured AI requests  
FR1.1. The AI Operator shall be able to submit a text request to the system.  
FR1.2. The system shall capture the final ordered messages accepted at the controlled service input, including each message’s content, role, and position.  
FR1.3. The system shall forward the captured messages to the configured model interface in their recorded order.  
FR1.4. The system shall provide the model response to the AI Operator after successful model execution.  
FR1.5. The system shall report model execution failure to the AI Operator.

FR2 \- Create and retain request evidence  
FR2.1. The system shall generate a fresh secret random value for each message in each accepted request.  
FR2.2. The system shall calculate a commitment for each message in an accepted request.  
FR2.3. The system shall construct a Merkle root that preserves the recorded message order.  
FR2.4. The system shall issue a signed receipt binding the request’s Merkle root to its unique request ID, stated model ID, and acceptance status.  
FR2.5. The system shall retain the accepted request’s messages, random values, and supporting evidence in off-chain storage.

FR3 \- Record receipt hashes on the blockchain  
FR3.1. The system shall submit the hash of a signed receipt to the selected blockchain.  
FR3.2. The system shall retain the transaction reference returned by a successful blockchain submission.  
FR3.3. The system shall report blockchain submission failure to the AI Operator.  
FR3.4. The system shall report whether a referenced blockchain transaction is pending or has reached the required confirmation threshold.

FR4 \- Generate selective disclosure packages  
FR4.1. The AI Operator shall be able to select a recorded request and a message position for disclosure.  
FR4.2. The system shall generate a disclosure package containing the selected message’s content, role, position, original random value, Merkle inclusion proof, and supporting signed receipt.  
FR4.3. The system shall include the recorded blockchain transaction reference in the disclosure package for a request with an available reference.  
FR4.4. The system shall report that a disclosure package cannot be generated for a selection with missing required evidence.  
FR5 \- Verify disclosed evidence  
FR5.1. The Investigator shall be able to submit a disclosure package, an expected request ID, and a trusted signing public key for verification.  
FR5.2. The system shall check the disclosure package against the supported package format.  
FR5.3. The system shall verify the receipt signature using the trusted signing public key supplied by the Investigator.  
FR5.4. The system shall compare the signed request ID with the expected request ID supplied by the Investigator.  
FR5.5. The system shall check that the signed receipt records acceptance of the request.  
FR5.6. The system shall verify the disclosed message’s inclusion in the request represented by the signed receipt.  
FR5.7. The system shall check the blockchain registration identified by the disclosure package against the hash of the supplied signed receipt.  
FR5.8. The system shall check the blockchain registration against the required confirmation threshold.  
FR5.9. The system shall return one verification status from the set VALID, INVALID, PENDING, and ERROR.  
FR5.10. The system shall include the check time in each verification result.  
FR5.11. The system shall include an explanation of the returned status in each verification result.

### **Non-functional requirements**

NFR1 \- Privacy and limited disclosure  
NFR1.1. The system shall restrict access to private messages and their random values retained in off-chain storage to authorised users.  
NFR1.2. The system shall limit the application’s blockchain evidence payload to the signed receipt hash.  
NFR1.3. The system shall exclude the contents and random values of unselected messages from each disclosure package.

NFR2 \- Evidence integrity and verification correctness  
NFR2.1. The system shall apply the same message encoding and commitment rules during evidence creation and verification.  
NFR2.2. The system shall return VALID for the defined test cases containing unchanged evidence, matching request information, and sufficient blockchain confirmation.  
NFR2.3. The system shall return a status other than VALID for each defined test case containing altered message content, role, position, or random value.  
NFR2.4. The system shall return a status other than VALID for each defined test case containing an invalid receipt signature.  
NFR2.5. The system shall return a status other than VALID for each defined test case containing a request ID that differs from the expected request ID.

NFR3 \- Reliable handling of external failures  
NFR3.1. The system shall preserve an issued acceptance receipt and its retained evidence following a model-call failure.  
NFR3.2. The system shall preserve an issued acceptance receipt and its retained evidence following a blockchain-submission failure.  
NFR3.3. The system shall distinguish evidence-check failures from external-service unavailability in its verification results.  
NFR3.4. The system shall return a status other than VALID for incomplete verification.  
NFR3.5. The system shall return a status other than VALID for verification with insufficient blockchain confirmation.

NFR4 \- Clear results and evidence limitations  
NFR4.1. The system shall explain the reported request outcome.  
NFR4.2. The system shall explain the reported blockchain status.  
NFR4.3. The system shall explain the reported verification status.  
NFR4.4. The accompanying interface text or documentation shall describe request acceptance and successful model execution as separate outcomes.  
NFR4.5. The accompanying interface text or documentation shall state that a valid receipt does not establish whether the model understood or followed the instructions.

NFR5 \- Performance and processing overhead  
NFR5.1. The system shall make the model outcome available without waiting for blockchain confirmation.  
NFR5.2. The system shall make the blockchain submission outcome available without waiting for blockchain confirmation.  
NFR5.3. The project evaluation shall measure disclosure package size for different prompt sizes.  
NFR5.4. The project evaluation shall measure verification time for different prompt sizes.  
NFR5.5. The project evaluation shall measure the additional request latency introduced by evidence creation for different prompt sizes.  
NFR5.6. The project evaluation shall measure blockchain confirmation time for different prompt sizes.  
NFR5.7. The project evaluation shall measure blockchain transaction cost for different prompt sizes.  
NFR5.8. The project evaluation shall measure model response time separately from evidence creation and verification time.  
NFR5.9. The project evaluation shall compare the measured processing overhead with ordinary local logging.  
NFR5.10. The project evaluation shall compare the measured processing overhead with signed receipts retained without blockchain registration.

## Implementation

When the operator submits text, the service constructs the final message list from the configured system instruction, the optional developer instruction and the operator’s text. It assigns positions, creates fresh 32-byte random values and computes the ordered Merkle root. The service signs a canonical receipt with Ed25519. The signed fields include the request UUID, model ID, root, message count, acceptance status, UTC acceptance time, receipt ID, protocol version and signing-key ID. These fields express what the signing service accepted at its input boundary.

PostgreSQL commits the receipt, messages, random values and initial model-execution record in one transaction. A rollback prevents both external calls. After commit, two workers run in parallel. One forwards the ordered messages to the configured model and saves its outcome. The other hashes the complete signed receipt, calls the registry and saves the returned transaction reference. A protected submission record prevents an automatic duplicate send after an ambiguous response. The operator receives both outcomes as soon as the attempts finish. Confirmation is checked separately.

The registry accepts a 32-byte signed-receipt digest from its configured publisher and emits a registration event. An investigator obtains the expected UUID, trusted public key and registry configuration independently. The Java verifier parses the package, checks the signature and acceptance fields and reconstructs the root from the selected message. It then checks the referenced transaction, destination, input, execution receipt, event, canonical block and confirmation depth. Both the investigator web application and the standalone verifier can run with PostgreSQL offline.

### Browser demonstration

On 2 December 2026 the operator submitted “Name one colour of the Estonian flag.” The service accepted request `cdfac6ad-5d24-45e2-842d-d7eb6710a809`, displayed the model outcome and automatically submitted the receipt hash. Position 1 contained the operator’s question. The demonstrator downloaded that disclosure and supplied the independent investigator with the UUID and the test signer’s public certificate. With the private database stopped, the investigator obtained VALID. Appending “ Modified.” to the disclosed text produced INVALID.

![Operator submits the request and selects position 1](results/operator.png)

*Figure 1. The operator sees the acceptance, model and registration outcomes and can download one selected message.*

![Investigator verifies the original disclosure](results/VALID.png)

*Figure 2. A separate investigator process verifies the original package after PostgreSQL shutdown.*

![Investigator verifies the altered disclosure](results/INVALID.png)

*Figure 3. Changing the selected text causes the inclusion check to fail under the same trusted key and request ID.*

This demonstration used a local HTTP endpoint and a real deployed Hardhat contract. The local endpoint returned “Controlled local response”. The application recorded 164.02 ms for that single HTTP round trip, including connection setup. The repeatable comparison below uses a separate delay-controlled model. An end-to-end demonstration against hosted Groq requires a credentialed run of the live command in the [reproduction guide](README-ru.md). No hosted-model latency is reported for this series.

## Evaluation method

The experiment ran on Windows build 26300 with an AMD Ryzen 7 5800H and 16 logical processors. It used Java 21.0.10, Spring Boot 4.1.2, Maven 3.10.0, PostgreSQL 18.0, Node.js 24.22.1, Hardhat 3.21.2 and Solidity 0.8.34. PostgreSQL and the Hardhat node ran on loopback. A fresh registry used chain ID 31337, automining and a threshold of one confirmation. Source checksums identify the code used in addition to the repository commit. [Run configuration](results/environment.json) · [Source checksums](results/source-files.json)

The experimental unit was one request of 1, 3, 8, 32 or 128 messages of 256, 1,024 or 4,096 UTF-8 bytes **each**. The resulting input range was 256 to 524,288 bytes of content. Deterministic lowercase text gave the three modes byte-identical input per configuration. Production code generated fresh UUIDs, secret values and signatures for each acceptance. A test key was created for the run. The matrix exercised the ordered-message service input directly, allowing longer conversations than the operator’s single-text form constructs.

| Mode | Work performed per request | Evidence available afterwards |
| --- | --- | --- |
| A. Ordinary local log | Save the UUID and ordered role/content JSON as one PostgreSQL row, call the controlled model, update the row with the answer | Database record |
| B. Signed receipt | Build commitments and tree, sign the receipt, persist the evidence rows, call the same model and record its outcome | Locally verifiable receipt and selective inclusion proof |
| C. Signed receipt with blockchain | Apply the same evidence operations as B and run the actual registry submission service in parallel with the model | Receipt, inclusion proof and a transaction reference verifiable against the expected registry |

Each configuration used five warm-up repetitions followed by 30 measured repetitions **per mode**. The mode order rotated within repetitions. Configuration order was fixed. The benchmark invoked the production cryptographic, transaction and verification components from an instrumented test. It measured application processing from the start of logging or commitment through the return of both applicable outcomes. Browser rendering, startup, package download and subsequent verification were outside the request timer. All modes ran the same model task with a requested 10 ms sleep, timed separately. Scheduling could extend that interval. Mode C additionally timed observation of inclusion and confirmation on an independent worker. Mode A stored fewer database rows than B and C, so the comparison captures the actual storage burden of the two evidence formats.

Durations use a monotonic clock. For each configuration p50 is the median and p95 is the nearest-rank 95th percentile. Paired differences match repetitions within the same input configuration. Verification measured the service verifier with a reused HTTP client, including strict JSON parsing and the applicable cryptographic and RPC checks. It excluded process startup, certificate import and the web upload. Disclosure size counts the UTF-8 bytes of the actual package and proof object. First, middle and last positions were measured once each wherever distinct. The single-message case has one position and an empty sibling list. [All measured positions](positions.md)

The saved dataset includes the warm-ups, identified by negative repetition numbers. Tables exclude all warm-ups and retain all measured trials, including slow observations. The analysis checks the complete matrix, request-to-package links, expected verifier outcomes and gas-fee arithmetic before producing tables. [Requests](results/requests.jsonl) · [Disclosures](results/disclosures.jsonl) · [Negative cases](results/checks.jsonl)

## Experimental results

### Correctness

All 1,170 unchanged packages from 450 measured registrations returned VALID. The investigator selected distinct first, middle and last positions. The 15 configurations yielded 39 different size–position combinations. The negative trials produced 309 INVALID and 78 ERROR results, with zero VALID results. Each negative case changed one input of an original package from the first measured repetition. An unavailable reference was counted separately from a contradiction in the evidence.

| Condition | Trials | Observed status |
| --- | --- | --- |
| Unchanged confirmed package | 1170 | VALID |
| content | 39 | INVALID |
| expectedId | 39 | INVALID |
| missingReference | 39 | ERROR |
| otherTransaction | 39 | INVALID |
| position | 39 | INVALID |
| proof | 36 | INVALID |
| randomValue | 39 | INVALID |
| role | 39 | INVALID |
| signature | 39 | INVALID |
| unknownTransaction | 39 | ERROR |

### Request latency

Across configurations, median request duration ranged from 12.87 to 25.30 ms with a local log, from 15.39 to 42.29 ms with a signed receipt and from 15.28 to 42.50 ms with blockchain registration. Each row contains 30 measured requests per mode. Δ acceptance (B−A) isolates the added work before the external calls. The last two columns give median paired differences in complete request duration. A denotes the local log, B the signed receipt and C the full workflow.

| Messages | Bytes/message | A p50 ms | B p50 ms | C p50 ms | C p95 ms | Δ acceptance B−A ms | Δ total C−A ms | Δ total C−B ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 256 | 14.62 | 16.17 | 26.82 | 28.96 | 1.69 | 5.56 | 5.04 |
| 1 | 1024 | 17.79 | 16.11 | 15.28 | 28.69 | 1.54 | -0.85 | -0.68 |
| 1 | 4096 | 17.52 | 16.10 | 15.44 | 37.62 | 1.53 | -0.19 | -0.59 |
| 3 | 256 | 12.87 | 15.87 | 26.65 | 28.40 | 1.48 | 13.04 | 3.47 |
| 3 | 1024 | 12.89 | 15.71 | 26.75 | 28.84 | 1.39 | 12.70 | 10.46 |
| 3 | 4096 | 13.65 | 15.39 | 27.27 | 28.40 | 1.35 | 12.10 | 11.33 |
| 8 | 256 | 15.84 | 16.12 | 28.47 | 51.26 | 1.61 | 13.50 | 12.84 |
| 8 | 1024 | 14.17 | 15.89 | 26.48 | 28.06 | 1.49 | 10.37 | 10.34 |
| 8 | 4096 | 14.36 | 16.02 | 26.84 | 28.15 | 2.20 | 11.12 | 9.27 |
| 32 | 256 | 14.63 | 15.74 | 27.12 | 28.04 | 2.71 | 10.05 | 10.85 |
| 32 | 1024 | 16.21 | 15.88 | 26.86 | 28.03 | 2.44 | 6.16 | 9.64 |
| 32 | 4096 | 16.30 | 31.29 | 26.50 | 31.81 | 4.81 | 9.97 | -3.40 |
| 128 | 256 | 20.94 | 31.13 | 42.50 | 59.95 | 6.59 | 24.77 | 15.43 |
| 128 | 1024 | 25.30 | 31.45 | 26.19 | 31.88 | 5.50 | 2.16 | -4.75 |
| 128 | 4096 | 23.94 | 42.29 | 38.56 | 62.28 | 15.41 | 16.72 | 0.30 |

![Median request duration at 1,024 bytes per message](request-duration.svg)

### Time spent in individual operations

All entries are median milliseconds in mode C. The model column measures the controlled 10 ms wait plus scheduling. The model branch includes saving the outcome. The submission branch includes registry checks and saving the reference. The branches run in parallel.

| Messages | Bytes/message | Commit + tree | Sign | Save evidence | Model | Model branch | Submission branch |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 256 | 0.05 | 0.83 | 1.11 | 23.00 | 24.07 | 14.86 |
| 1 | 1024 | 0.04 | 0.73 | 0.95 | 11.19 | 12.05 | 12.76 |
| 1 | 4096 | 0.05 | 0.70 | 0.96 | 11.01 | 11.70 | 12.00 |
| 3 | 256 | 0.05 | 0.70 | 0.98 | 24.15 | 24.87 | 12.26 |
| 3 | 1024 | 0.05 | 0.68 | 1.01 | 23.82 | 24.86 | 11.74 |
| 3 | 4096 | 0.12 | 0.67 | 1.24 | 24.36 | 25.11 | 11.50 |
| 8 | 256 | 0.07 | 0.65 | 1.14 | 24.65 | 25.39 | 24.87 |
| 8 | 1024 | 0.11 | 0.66 | 1.21 | 23.67 | 24.31 | 10.75 |
| 8 | 4096 | 0.28 | 0.66 | 1.73 | 23.34 | 23.99 | 10.71 |
| 32 | 256 | 0.24 | 0.67 | 2.25 | 23.15 | 23.84 | 10.45 |
| 32 | 1024 | 0.39 | 0.66 | 2.32 | 22.70 | 23.40 | 10.33 |
| 32 | 4096 | 1.04 | 0.67 | 4.42 | 19.65 | 20.27 | 10.38 |
| 128 | 256 | 0.89 | 0.67 | 6.08 | 18.49 | 19.34 | 34.63 |
| 128 | 1024 | 1.54 | 0.67 | 7.00 | 16.50 | 17.06 | 10.42 |
| 128 | 4096 | 4.16 | 0.68 | 15.79 | 16.38 | 16.91 | 10.97 |

### Disclosure size and verification time

Each row describes the middle position (zero-based index ⌊n/2⌋). Size ranges cover the 30 serializations. The proof column counts the UTF-8 JSON object containing the sibling steps. Signed-only verification covers parsing, signature, request identity and message inclusion. Full verification adds the receipt hash and read-only registry checks. Local logs have no disclosure package or independent cryptographic verification.

| Messages | Bytes/message | Signed package (bytes) | Anchored package (bytes) | Proof (bytes) | B local p50 ms | C full p50 ms | C full p95 ms |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 256 | 1065–1068 | 1258 | 12 | 1.26 | 6.58 | 9.44 |
| 1 | 1024 | 1833–1836 | 2023–2026 | 12 | 1.05 | 4.97 | 7.86 |
| 1 | 4096 | 4905–4908 | 5095–5098 | 12 | 0.98 | 4.41 | 32.93 |
| 3 | 256 | 1245–1248 | 1435–1438 | 192 | 0.78 | 4.11 | 6.04 |
| 3 | 1024 | 2013–2016 | 2203–2206 | 192 | 0.76 | 4.02 | 5.88 |
| 3 | 4096 | 5085–5088 | 5275–5278 | 192 | 0.78 | 3.94 | 5.70 |
| 8 | 256 | 1336–1339 | 1526–1529 | 283 | 0.70 | 6.28 | 34.09 |
| 8 | 1024 | 2104–2107 | 2294–2297 | 283 | 0.72 | 3.37 | 5.62 |
| 8 | 4096 | 5176–5179 | 5366–5369 | 283 | 0.74 | 3.31 | 6.68 |
| 32 | 256 | 1520–1523 | 1710–1713 | 465 | 0.73 | 3.27 | 3.99 |
| 32 | 1024 | 2288–2291 | 2478–2481 | 465 | 0.71 | 3.10 | 5.16 |
| 32 | 4096 | 5360–5363 | 5550–5553 | 465 | 0.75 | 3.20 | 4.22 |
| 128 | 256 | 1703–1706 | 1893–1896 | 647 | 0.70 | 3.29 | 29.80 |
| 128 | 1024 | 2471–2474 | 2661–2664 | 647 | 0.73 | 3.08 | 5.46 |
| 128 | 4096 | 5543–5546 | 5733–5736 | 647 | 0.76 | 3.13 | 6.53 |

### Blockchain observation and cost

The observer starts as soon as the registration service returns a transaction reference. The clock starts on entry to the registration service. Inclusion ends at the receipt read. Confirmation ends after the canonical block and depth check. The fee equals gas used multiplied by the effective gas price. One gwei equals one billion wei. These quantities apply to the Hardhat network. The two local baselines submit zero transactions.

| Messages | Bytes/message | Inclusion p50 ms | Confirmation p50 ms | Confirmation p95 ms | Gas used | Price (wei/gas) | Median fee (gwei) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 256 | 16.20 | 20.99 | 27.30 | 45644–45656 | 10429872–498089704 | 3297.571828 |
| 1 | 1024 | 13.78 | 17.34 | 23.10 | 45656 | 98149–4686990 | 31.034438 |
| 1 | 4096 | 12.93 | 16.42 | 57.24 | 45632–45656 | 927–44109 | 0.292150 |
| 3 | 256 | 13.15 | 16.32 | 20.77 | 45644–45656 | 15–418 | 0.003036 |
| 3 | 1024 | 12.87 | 16.03 | 23.05 | 45632–45656 | 10 | 0.000457 |
| 3 | 4096 | 12.30 | 15.16 | 21.14 | 45632–45656 | 10 | 0.000457 |
| 8 | 256 | 31.80 | 45.86 | 62.76 | 45632–45656 | 10 | 0.000457 |
| 8 | 1024 | 11.44 | 14.09 | 17.35 | 45644–45656 | 10 | 0.000457 |
| 8 | 4096 | 11.40 | 13.93 | 15.62 | 45632–45656 | 10 | 0.000457 |
| 32 | 256 | 11.25 | 14.12 | 17.33 | 45644–45656 | 10 | 0.000457 |
| 32 | 1024 | 10.96 | 13.30 | 16.05 | 45644–45656 | 10 | 0.000457 |
| 32 | 4096 | 11.12 | 13.37 | 15.87 | 45644–45656 | 10 | 0.000457 |
| 128 | 256 | 36.44 | 44.67 | 69.56 | 45644–45656 | 10 | 0.000457 |
| 128 | 1024 | 11.01 | 13.35 | 16.66 | 45632–45656 | 10 | 0.000457 |
| 128 | 4096 | 11.57 | 13.83 | 58.48 | 45644–45656 | 10 | 0.000457 |

### Failure handling and access

The registry contract test passed the authorised-publisher, duplicate-registration and stored-digest checks. In the first JVM test phase 51 cases passed. One restart-only case was deferred and passed after restarting PostgreSQL in a fresh process. Disabling automining made it possible to observe the request returning its model result and registration reference while the verifier still reported PENDING. A controlled depth test exercised a mined transaction below the required threshold. An HTTP 429 response left the accepted request and receipt available. A simulated failure before blockchain submission preserved the receipt. An ambiguous send produced UNKNOWN and the recovery test checked for an existing registration before considering another submission. [Regression results](results/regression.json) · [Contract test](results/contract-test.txt)

With the database stopped, the standalone verifier returned ERROR for a locally correct package without a blockchain reference and VALID for the anchored package. With an unreachable RPC endpoint it returned ERROR and identified the connection failure. This experiment exposed a missing connection-error description in the prototype. The final implementation reports the unavailable RPC endpoint and the repeatable test checks the explanation. The database privileges check allowed the application role to read private message rows and denied that privilege to an unprivileged role. The local operator web interface trusts the local user and offers no per-user authentication. [Restart results](results/restart.json) · [RPC outage](results/unavailable-rpc.json) · [Access check](results/database-access.json)

## Discussion and conclusion

For eight messages of 1,024 bytes each, the middle disclosure occupied 2,294–2,297 bytes, including 283 bytes of serialized Merkle proof. The investigator checked it locally in about 0.72 ms using the signed-only package. The full check with the local registry took 3.37 ms at the median. With 128 messages of 4,096 bytes each, the middle package occupied 5,733–5,736 bytes for a request containing 524,288 bytes of text. Its seven sibling hashes occupied 647 bytes in the proof JSON. Increasing the selected message length adds its text directly to the package. Increasing the hidden conversation length adds siblings according to the shape of the tree.

For the largest configuration the median commitment and tree computation took 4.16 ms, signing took 0.68 ms and saving the evidence took 15.79 ms. The median paired increase in acceptance time over ordinary logging was 15.41 ms. At eight messages of 1,024 bytes it was 1.49 ms. The signed-only comparison exposes the local cost of creating independently checkable evidence. Blockchain registration adds a separately observable record, a transaction fee and a dependency on an available node for full verification. Its parallel execution can overlap the model call. The measured total therefore depends on which branch finishes last, scheduler delays and database activity. Small or negative paired differences in particular configurations do not establish a general speed advantage.

The registry submits one digest for every prompt size. Gas usage stayed in a narrow range because each registration called the same contract function with the same argument length. The local effective gas price fell as the series advanced, and sizes were tested in fixed order. The fee differences across these configurations cannot be attributed to prompt length. One-confirmation timings include client and RPC work on an automining developer node. Public-network block intervals, congestion, costs and resistance to chain rewriting require separate measurements.

The security result concerns the tested service boundary. A valid package identifies a message in the request acknowledged by the trusted signer and binds the signed receipt to a transaction in the expected registry. The operator controls the development chain and an investigator must trust the selected RPC source and its canonical view. The service and signing key must be trustworthy at issuance. The acceptance timestamp is supplied by the service. Neither this timestamp nor the block time establishes exactly when the external provider processed the request. The proof reveals the selected message, its role, position, request message count and sibling hashes. Hidden instructions may conflict with the disclosed instruction. A receipt establishes neither model compliance nor completeness of the service’s historical log.

Private message contents and their random values reside in PostgreSQL. Loss of those values can prevent a new disclosure. An exported package can still be checked using its original trusted public key while the chain history remains available. Loss of a signing-key password affects future use of that private key. The prototype relies on the operating system and database roles to protect locally stored material. Sharing the operator interface across users would need an application-level access policy.

Within these conditions, the prototype answered the research question for selective inclusion and signed service acceptance. Ordinary logging gave the operator the lowest-complexity record. Signed receipts added local third-party verification. Registration added evidence that an investigator could check outside the private database. The measured costs, the bounded negative tests and the trust assumptions define what the prototype demonstrates. The remaining empirical item for O3 is a recorded run against hosted Groq. [Requirements and use-case evidence](traceability.md)
