// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";
import {Pausable} from "@openzeppelin/contracts/utils/Pausable.sol";
import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";
import {CommissionManager} from "./CommissionManager.sol";

/// @title Deposito en garantia de un pedido
/// @notice El comprador deposita; al confirmarse la entrega se acredita al vendedor menos la
/// comision. Los fondos se retiran por cada beneficiario (patron de retiro), nunca se empujan.
/// @dev Solo para redes de prueba: custodiar valor de terceros requiere concepto juridico.
contract PaymentEscrow is AccessControl, Pausable, ReentrancyGuard {
    /// @notice Confirma entregas
    bytes32 public constant OPERATOR_ROLE = keccak256("OPERATOR_ROLE");
    /// @notice Solo el contrato de reembolsos
    bytes32 public constant REFUND_ROLE = keccak256("REFUND_ROLE");

    enum State {
        None,
        Funded,
        Disputed,
        Settled
    }

    struct Escrow {
        address payer;
        address payee;
        uint256 amount;
        bytes32 service;
        State state;
    }

    CommissionManager public immutable commissions;
    address public immutable treasury;

    mapping(bytes32 orderId => Escrow) private _escrows;
    mapping(address account => uint256) public balanceOf;

    event Funded(bytes32 indexed orderId, address indexed payer, address indexed payee, uint256 amount);
    event Disputed(bytes32 indexed orderId, address indexed by);
    event Released(bytes32 indexed orderId, uint256 toPayee, uint256 commission);
    event Refunded(bytes32 indexed orderId, uint256 toPayer, uint256 toPayee, uint256 commission);
    event Withdrawn(address indexed account, uint256 amount);

    error AlreadyExists(bytes32 orderId);
    error InvalidState(bytes32 orderId, State state);
    error InvalidAmount();
    error InvalidParty();
    error NotAllowed();
    error NothingToWithdraw();
    error TransferFailed();
    error ZeroAddress();

    constructor(address admin, CommissionManager commissionManager, address treasuryAccount) {
        if (admin == address(0) || address(commissionManager) == address(0) || treasuryAccount == address(0)) {
            revert ZeroAddress();
        }
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
        commissions = commissionManager;
        treasury = treasuryAccount;
    }

    /// @param orderId resumen criptografico del pedido; nunca datos personales
    function fund(bytes32 orderId, address payee, bytes32 service) external payable whenNotPaused {
        if (_escrows[orderId].state != State.None) revert AlreadyExists(orderId);
        if (msg.value == 0) revert InvalidAmount();
        if (payee == address(0) || payee == msg.sender) revert InvalidParty();
        _escrows[orderId] = Escrow(msg.sender, payee, msg.value, service, State.Funded);
        emit Funded(orderId, msg.sender, payee, msg.value);
    }

    /// @notice El comprador o el operador confirman la entrega
    function release(bytes32 orderId) external whenNotPaused {
        Escrow storage escrow = _escrows[orderId];
        if (escrow.state != State.Funded) revert InvalidState(orderId, escrow.state);
        if (msg.sender != escrow.payer && !hasRole(OPERATOR_ROLE, msg.sender)) revert NotAllowed();
        escrow.state = State.Settled;
        uint256 commission = commissions.commissionFor(escrow.service, escrow.amount);
        uint256 toPayee = escrow.amount - commission;
        balanceOf[escrow.payee] += toPayee;
        balanceOf[treasury] += commission;
        emit Released(orderId, toPayee, commission);
    }

    /// @notice Congela el deposito: ya no puede liberarse sin pasar por reembolsos
    function dispute(bytes32 orderId) external {
        Escrow storage escrow = _escrows[orderId];
        if (escrow.state != State.Funded) revert InvalidState(orderId, escrow.state);
        if (msg.sender != escrow.payer && msg.sender != escrow.payee && !hasRole(OPERATOR_ROLE, msg.sender)) {
            revert NotAllowed();
        }
        escrow.state = State.Disputed;
        emit Disputed(orderId, msg.sender);
    }

    /// @notice Reparte un deposito: lo reembolsado vuelve al comprador y la comision solo se
    /// cobra sobre lo que recibe el vendedor
    function settleWithRefund(bytes32 orderId, uint256 refundAmount) external onlyRole(REFUND_ROLE) {
        Escrow storage escrow = _escrows[orderId];
        if (escrow.state != State.Funded && escrow.state != State.Disputed) {
            revert InvalidState(orderId, escrow.state);
        }
        if (refundAmount == 0 || refundAmount > escrow.amount) revert InvalidAmount();
        escrow.state = State.Settled;
        uint256 remaining = escrow.amount - refundAmount;
        uint256 commission = commissions.commissionFor(escrow.service, remaining);
        balanceOf[escrow.payer] += refundAmount;
        balanceOf[escrow.payee] += remaining - commission;
        balanceOf[treasury] += commission;
        emit Refunded(orderId, refundAmount, remaining - commission, commission);
    }

    /// @notice Disponible incluso en pausa: nadie puede retener fondos ya acreditados
    function withdraw() external nonReentrant {
        uint256 amount = balanceOf[msg.sender];
        if (amount == 0) revert NothingToWithdraw();
        balanceOf[msg.sender] = 0;
        emit Withdrawn(msg.sender, amount);
        (bool sent, ) = msg.sender.call{value: amount}("");
        if (!sent) revert TransferFailed();
    }

    function escrowOf(bytes32 orderId) external view returns (Escrow memory) {
        return _escrows[orderId];
    }

    function pause() external onlyRole(DEFAULT_ADMIN_ROLE) {
        _pause();
    }

    function unpause() external onlyRole(DEFAULT_ADMIN_ROLE) {
        _unpause();
    }
}
