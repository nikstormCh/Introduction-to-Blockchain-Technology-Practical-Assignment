// SPDX-License-Identifier: UNLICENSED
pragma solidity ^0.8.34;

contract ReceiptRegistry {
  address public immutable publisher;
  mapping(bytes32 => bool) private registered;

  error InvalidPublisher();
  error UnauthorizedPublisher();
  event ReceiptRegistered(bytes32 indexed receiptHash);

  constructor(address publisherAddress) {
    if (publisherAddress == address(0)) revert InvalidPublisher();
    publisher = publisherAddress;
  }

  function register(bytes32 receiptHash) external {
    if (msg.sender != publisher) revert UnauthorizedPublisher();
    if (registered[receiptHash]) return;

    registered[receiptHash] = true;
    emit ReceiptRegistered(receiptHash);
  }

  function contains(bytes32 receiptHash) external view returns (bool) {
    return registered[receiptHash];
  }
}
