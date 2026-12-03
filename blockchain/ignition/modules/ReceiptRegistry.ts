import { buildModule } from "@nomicfoundation/hardhat-ignition/modules";

export default buildModule("ReceiptRegistryModule", (m) => {
  const publisher = m.getParameter("publisher");
  const registry = m.contract("ReceiptRegistry", [publisher]);
  return { registry };
});
