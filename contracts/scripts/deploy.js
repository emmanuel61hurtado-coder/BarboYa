// Despliega los contratos en una red local y concede los permisos a la cuenta de la API.
const fs = require('node:fs')
const path = require('node:path')
const { ethers, network } = require('hardhat')

async function main() {
  const { chainId } = await ethers.provider.getNetwork()
  // Salvaguarda: estos contratos no estan auditados ni tienen concepto juridico
  if (chainId !== 31337n) throw new Error(`Solo se despliega en la red local (cadena ${chainId})`)

  const [admin, service, treasury] = await ethers.getSigners()
  const apiAccount = process.env.API_ACCOUNT || service.address

  const deploy = async (name, ...args) => {
    const contract = await ethers.deployContract(name, args)
    await contract.waitForDeployment()
    return contract
  }
  const commissions = await deploy('CommissionManager', admin.address)
  const escrow = await deploy('PaymentEscrow', admin.address, await commissions.getAddress(), treasury.address)
  const refunds = await deploy('RefundManager', admin.address, await escrow.getAddress())
  const verification = await deploy('OrderVerification', admin.address)
  const reputation = await deploy('ReputationRegistry', admin.address)

  const grant = async (contract, role, account) => (await contract.grantRole(await contract[role](), account)).wait()
  await grant(verification, 'VERIFIER_ROLE', apiAccount)
  await grant(reputation, 'REPORTER_ROLE', apiAccount)
  await grant(escrow, 'OPERATOR_ROLE', apiAccount)
  await grant(escrow, 'REFUND_ROLE', await refunds.getAddress())
  await grant(refunds, 'ARBITER_ROLE', admin.address)
  await (await commissions.setRate(ethers.id('SHOP'), 1000)).wait()

  const result = {
    network: network.name,
    chainId: Number(chainId),
    apiAccount,
    CommissionManager: await commissions.getAddress(),
    PaymentEscrow: await escrow.getAddress(),
    RefundManager: await refunds.getAddress(),
    OrderVerification: await verification.getAddress(),
    ReputationRegistry: await reputation.getAddress(),
  }
  const folder = path.join(__dirname, '..', 'deployments')
  fs.mkdirSync(folder, { recursive: true })
  fs.writeFileSync(path.join(folder, 'localhost.json'), JSON.stringify(result, null, 2))
  console.log(JSON.stringify(result, null, 2))
}

main().catch((error) => {
  console.error(error.message)
  process.exitCode = 1
})
