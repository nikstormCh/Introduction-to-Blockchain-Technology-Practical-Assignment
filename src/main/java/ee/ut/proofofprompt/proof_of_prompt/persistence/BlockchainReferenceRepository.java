package ee.ut.proofofprompt.proof_of_prompt.persistence;

import ee.ut.proofofprompt.proof_of_prompt.blockchain.BlockchainReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class BlockchainReferenceRepository {
    private final JdbcTemplate database;

    public BlockchainReferenceRepository(JdbcTemplate database) {
        this.database = database;
    }

    public Optional<BlockchainReference> findReference(UUID requestId) {
        return database.query("""
                SELECT chain_id, registry_address, transaction_hash FROM proof_of_prompt.blockchain_references
                WHERE accepted_request_id = ?
                """, (row, number) -> new BlockchainReference(row.getBigDecimal(1).toBigIntegerExact(),
                row.getString(2), row.getString(3)), requestId).stream().findFirst();
    }

    public void saveReference(UUID requestId, BlockchainReference reference) {
        database.update("""
                INSERT INTO proof_of_prompt.blockchain_references
                (accepted_request_id, chain_id, registry_address, transaction_hash) VALUES (?, ?, ?, ?)
                """, requestId, new java.math.BigDecimal(reference.chainId()), reference.registryAddress(), reference.transactionHash());
    }

}
