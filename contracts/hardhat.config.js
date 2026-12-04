require('@nomicfoundation/hardhat-ethers')
require('@nomicfoundation/hardhat-chai-matchers')

/**
 * Solo redes locales. No se agregan redes publicas sin concepto juridico y una
 * auditoria de los contratos; las claves nunca se escriben en este archivo.
 */
module.exports = {
  solidity: {
    version: '0.8.28',
    settings: { optimizer: { enabled: true, runs: 200 }, evmVersion: 'cancun' },
  },
  networks: {
    localhost: { url: process.env.LOCAL_RPC_URL || 'http://127.0.0.1:8545' },
  },
}
