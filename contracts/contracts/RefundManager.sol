// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";
import {PaymentEscrow} from "./PaymentEscrow.sol";

/// @title Solicitudes de reembolso decididas por una persona autorizada
/// @notice El comprador pide; quien arbitra aprueba el total o una parte, o rechaza
contract RefundManager is AccessControl {
    bytes32 public constant ARBITER_ROLE = keccak256("ARBITER_ROLE");

    enum Status {
        None,
        Requested,
        Approved,
        Rejected
    }

    struct Request {
        uint256 amount;
        bytes32 reasonHash;
        Status status;
    }

    PaymentEscrow public immutable escrow;
    mapping(bytes32 orderId => Request) private _requests;

    event Requested(bytes32 indexed orderId, uint256 amount, bytes32 reasonHash);
    event Approved(bytes32 indexed orderId, uint256 amount, address indexed arbiter);
    event Rejected(bytes32 indexed orderId, address indexed arbiter);

    error NotPayer();
    error InvalidAmount();
    error InvalidStatus(Status status);
    error ZeroAddress();

    constructor(address admin, PaymentEscrow paymentEscrow) {
        if (admin == address(0) || address(paymentEscrow) == address(0)) revert ZeroAddress();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
        escrow = paymentEscrow;
    }

    /// @param reasonHash resumen del motivo; el texto se guarda fuera de la cadena
    function request(bytes32 orderId, uint256 amount, bytes32 reasonHash) external {
        PaymentEscrow.Escrow memory held = escrow.escrowOf(orderId);
        if (msg.sender != held.payer) revert NotPayer();
        if (held.state != PaymentEscrow.State.Funded && held.state != PaymentEscrow.State.Disputed) {
            revert InvalidStatus(_requests[orderId].status);
        }
        if (amount == 0 || amount > held.amount) revert InvalidAmount();
        if (_requests[orderId].status != Status.None) revert InvalidStatus(_requests[orderId].status);
        _requests[orderId] = Request(amount, reasonHash, Status.Requested);
        emit Requested(orderId, amount, reasonHash);
    }

    /// @param amount puede ser menor que lo pedido, nunca mayor
    function approve(bytes32 orderId, uint256 amount) external onlyRole(ARBITER_ROLE) {
        Request storage pending = _requests[orderId];
        if (pending.status != Status.Requested) revert InvalidStatus(pending.status);
        if (amount == 0 || amount > pending.amount) revert InvalidAmount();
        pending.status = Status.Approved;
        pending.amount = amount;
        emit Approved(orderId, amount, msg.sender);
        escrow.settleWithRefund(orderId, amount);
    }

    function reject(bytes32 orderId) external onlyRole(ARBITER_ROLE) {
        Request storage pending = _requests[orderId];
        if (pending.status != Status.Requested) revert InvalidStatus(pending.status);
        pending.status = Status.Rejected;
        emit Rejected(orderId, msg.sender);
    }

    function requestOf(bytes32 orderId) external view returns (Request memory) {
        return _requests[orderId];
    }
}
