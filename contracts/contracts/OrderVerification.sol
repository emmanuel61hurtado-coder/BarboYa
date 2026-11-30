// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";

/// @title Constancia de que un pedido se entrego
/// @notice Solo guarda resumenes criptograficos: ni nombres, ni direcciones, ni fotos
contract OrderVerification is AccessControl {
    bytes32 public constant VERIFIER_ROLE = keccak256("VERIFIER_ROLE");

    struct Record {
        bytes32 dataHash;
        uint64 recordedAt;
    }

    mapping(bytes32 orderId => Record) private _records;

    event OrderRecorded(bytes32 indexed orderId, bytes32 dataHash, uint64 recordedAt);

    error AlreadyRecorded(bytes32 orderId);
    error EmptyHash();
    error ZeroAddress();

    constructor(address admin) {
        if (admin == address(0)) revert ZeroAddress();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
    }

    /// @notice Una constancia no se puede cambiar ni borrar
    function record(bytes32 orderId, bytes32 dataHash) external onlyRole(VERIFIER_ROLE) {
        if (orderId == bytes32(0) || dataHash == bytes32(0)) revert EmptyHash();
        if (_records[orderId].recordedAt != 0) revert AlreadyRecorded(orderId);
        uint64 moment = uint64(block.timestamp);
        _records[orderId] = Record(dataHash, moment);
        emit OrderRecorded(orderId, dataHash, moment);
    }

    function recordOf(bytes32 orderId) external view returns (Record memory) {
        return _records[orderId];
    }

    function matches(bytes32 orderId, bytes32 dataHash) external view returns (bool) {
        return _records[orderId].recordedAt != 0 && _records[orderId].dataHash == dataHash;
    }
}
