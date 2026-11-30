// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {PaymentEscrow} from "../PaymentEscrow.sol";

/// @notice Solo para pruebas: intenta retirar dos veces al recibir fondos
contract Reenterer {
    PaymentEscrow private immutable _escrow;
    bool public blocked;

    constructor(PaymentEscrow escrow) {
        _escrow = escrow;
    }

    function pull() external {
        _escrow.withdraw();
    }

    receive() external payable {
        try _escrow.withdraw() {} catch {
            blocked = true;
        }
    }
}
