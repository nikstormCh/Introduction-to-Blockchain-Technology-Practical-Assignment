import assert from "node:assert/strict";
import { it } from "node:test";
import { network } from "hardhat";

// Signed receipt from RequestAcceptanceReceiptTest (protocol v1).
const receiptHash = "0x566630fcf1f51451105fa8ced00977273b09dcef2fad24c48f1a5e97bede3f2c";
const otherHash = "0x566630fcf1f51451105fa8ced00977273b09dcef2fad24c48f1a5e97bede3f2d";

it("registers the signed receipt once and restricts writes to the configured publisher", async () => {
  const { viem } = await network.create();
  const client = await viem.getPublicClient();
  const [deployer, publisher] = await viem.getWalletClients();
  const registry = await viem.deployContract("ReceiptRegistry", [publisher.account.address]);

  assert.equal(await registry.read.contains([receiptHash]), false);
  await viem.assertions.revertWithCustomError(
    registry.write.register([receiptHash], { account: deployer.account }),
    registry,
    "UnauthorizedPublisher",
  );
  assert.equal(await registry.read.contains([receiptHash]), false);
  await viem.assertions.emitWithArgs(
    registry.write.register([receiptHash], { account: publisher.account }),
    registry, "ReceiptRegistered", [receiptHash],
  );
  assert.equal(await registry.read.contains([receiptHash]), true);
  assert.equal(await registry.read.contains([otherHash]), false);

  const hash = await registry.write.register([receiptHash], { account: publisher.account });
  const repeat = await client.waitForTransactionReceipt({ hash });
  assert.equal(repeat.status, "success");
  assert.equal(repeat.logs.length, 0);
  assert.equal(await registry.read.contains([receiptHash]), true);
});
