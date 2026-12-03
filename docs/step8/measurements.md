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
