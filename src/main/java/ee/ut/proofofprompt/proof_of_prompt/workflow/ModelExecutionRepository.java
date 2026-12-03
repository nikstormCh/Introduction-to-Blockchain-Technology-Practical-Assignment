package ee.ut.proofofprompt.proof_of_prompt.workflow;

import org.springframework.dao.IncorrectUpdateSemanticsDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Repository
public class ModelExecutionRepository {
    private final JdbcTemplate database;

    public ModelExecutionRepository(JdbcTemplate database) {
        this.database = database;
    }

    public java.util.Optional<ModelExecutionOutcome> findOutcome(UUID requestId) {
        return database.query("""
                SELECT execution_status, model_response_utf8, failure_description
                FROM proof_of_prompt.model_executions WHERE accepted_request_id = ?
                """, (row, number) -> new ModelExecutionOutcome(ModelExecutionStatus.valueOf(row.getString(1)),
                row.getBytes(2) == null ? null : new String(row.getBytes(2), StandardCharsets.UTF_8),
                row.getString(3)), requestId).stream().findFirst();
    }

    @Transactional
    public void recordFinalOutcome(UUID acceptedRequestId, ModelExecutionOutcome outcome) {
        byte[] responseBytes = outcome.modelResponse() == null ? null : outcome.modelResponse().getBytes(StandardCharsets.UTF_8);
        int changedRows = database.update("""
                UPDATE proof_of_prompt.model_executions
                   SET execution_status = ?, model_response_utf8 = ?, failure_description = ?
                 WHERE accepted_request_id = ? AND execution_status = 'NOT_STARTED'
                """, outcome.executionStatus().name(), responseBytes, outcome.failureDescription(), acceptedRequestId);
        if (changedRows != 1) {
            throw new IncorrectUpdateSemanticsDataAccessException("No unfinished execution for the accepted request");
        }
    }
}
