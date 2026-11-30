// SPDX-License-Identifier: UNLICENSED
pragma solidity 0.8.28;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";

/// @title Registro de calificaciones de entregas
/// @notice Cada calificacion se identifica por un resumen; no guarda comentarios ni personas.
/// Ocultar una calificacion la descuenta del total y queda a la vista en el historial.
contract ReputationRegistry is AccessControl {
    bytes32 public constant REPORTER_ROLE = keccak256("REPORTER_ROLE");

    struct Rating {
        bytes32 subject;
        uint8 stars;
        bool counted;
    }

    struct Total {
        uint128 stars;
        uint128 count;
    }

    mapping(bytes32 ratingId => Rating) private _ratings;
    mapping(bytes32 subject => Total) private _totals;

    event Rated(bytes32 indexed ratingId, bytes32 indexed subject, uint8 stars);
    event VisibilityChanged(bytes32 indexed ratingId, bytes32 indexed subject, bool counted);

    error AlreadyRated(bytes32 ratingId);
    error UnknownRating(bytes32 ratingId);
    error InvalidStars(uint8 stars);
    error NoChange();
    error EmptyHash();
    error ZeroAddress();

    constructor(address admin) {
        if (admin == address(0)) revert ZeroAddress();
        _grantRole(DEFAULT_ADMIN_ROLE, admin);
    }

    function rate(bytes32 ratingId, bytes32 subject, uint8 stars) external onlyRole(REPORTER_ROLE) {
        if (ratingId == bytes32(0) || subject == bytes32(0)) revert EmptyHash();
        if (stars < 1 || stars > 5) revert InvalidStars(stars);
        if (_ratings[ratingId].stars != 0) revert AlreadyRated(ratingId);
        _ratings[ratingId] = Rating(subject, stars, true);
        _totals[subject].stars += stars;
        _totals[subject].count += 1;
        emit Rated(ratingId, subject, stars);
    }

    function setCounted(bytes32 ratingId, bool counted) external onlyRole(REPORTER_ROLE) {
        Rating storage rating = _ratings[ratingId];
        if (rating.stars == 0) revert UnknownRating(ratingId);
        if (rating.counted == counted) revert NoChange();
        rating.counted = counted;
        Total storage total = _totals[rating.subject];
        if (counted) {
            total.stars += rating.stars;
            total.count += 1;
        } else {
            total.stars -= rating.stars;
            total.count -= 1;
        }
        emit VisibilityChanged(ratingId, rating.subject, counted);
    }

    function ratingOf(bytes32 ratingId) external view returns (Rating memory) {
        return _ratings[ratingId];
    }

    function totalOf(bytes32 subject) external view returns (uint128 stars, uint128 count) {
        Total memory total = _totals[subject];
        return (total.stars, total.count);
    }
}
