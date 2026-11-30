// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";

/// @title Comisiones de la plataforma por tipo de servicio, en puntos basicos
/// @notice Ninguna comision puede superar el tope fijado aqui, ni por el administrador
contract CommissionManager is AccessControl {
    uint16 public constant MAX_BPS = 3_000; // 30 %
    uint16 private constant DENOMINATOR = 10_000;

    mapping(bytes32 service => uint16 bps) private _rates;

    event RateChanged(bytes32 indexed service, uint16 previousBps, uint16 newBps);

    error RateTooHigh(uint16 bps);
    error ZeroAddress();

    constructor(address admin) {
        if (admin == address(0)) revert ZeroAddress();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
    }

    function setRate(bytes32 service, uint16 bps) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (bps > MAX_BPS) revert RateTooHigh(bps);
        emit RateChanged(service, _rates[service], bps);
        _rates[service] = bps;
    }

    function rateOf(bytes32 service) public view returns (uint16) {
        return _rates[service];
    }

    /// @return comision redondeada hacia abajo, nunca mayor que el valor
    function commissionFor(bytes32 service, uint256 amount) external view returns (uint256) {
        return (amount * _rates[service]) / DENOMINATOR;
    }
}
