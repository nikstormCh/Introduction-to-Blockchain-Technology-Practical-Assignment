package ee.ut.proofofprompt.proof_of_prompt.blockchain;

import java.io.IOException;

final class ReceiptSubmissionUncertainException extends IOException {
    ReceiptSubmissionUncertainException(Throwable cause) {
        super("The node may have accepted the transaction, but its hash could not be established", cause);
    }
}
