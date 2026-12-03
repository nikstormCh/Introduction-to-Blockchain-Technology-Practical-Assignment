import { network } from "hardhat";
import { isAddress, isHex } from "viem";

const address = process.env.PROOF_BLOCKCHAIN_REGISTRY_ADDRESS;
const hash = process.env.PROOF_RECEIPT_HASH;
const expectedChainId = BigInt(process.env.PROOF_BLOCKCHAIN_CHAIN_ID ?? "31337");
if (!address || !isAddress(address)) throw new Error("Expected PROOF_BLOCKCHAIN_REGISTRY_ADDRESS");
if (!hash || !isHex(hash) || hash.length !== 66) {
  throw new Error("Expected PROOF_RECEIPT_HASH as 0x followed by 64 hex digits");
}

const { viem } = await network.create();
const client = await viem.getPublicClient();
const chainId = await client.getChainId();
if (BigInt(chainId) !== expectedChainId) throw new Error(`Unexpected chain ID ${chainId}`);
const registry = await viem.getContractAt("ReceiptRegistry", address);
const registered = await registry.read.contains([hash]);
console.log({ chainId, registry: address, receiptHash: hash, registered });
