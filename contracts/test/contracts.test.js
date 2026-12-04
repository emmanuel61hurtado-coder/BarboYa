const { expect } = require('chai')
const { ethers } = require('hardhat')

const id = (text) => ethers.id(text)
const SHOP = id('SHOP')
const ONE = ethers.parseEther('1')

async function deploy() {
  const [admin, treasury, buyer, seller, operator, arbiter, stranger] = await ethers.getSigners()
  const commissions = await ethers.deployContract('CommissionManager', [admin.address])
  const escrow = await ethers.deployContract('PaymentEscrow', [
    admin.address,
    await commissions.getAddress(),
    treasury.address,
  ])
  const refunds = await ethers.deployContract('RefundManager', [admin.address, await escrow.getAddress()])
  await commissions.setRate(SHOP, 1000)
  await escrow.grantRole(await escrow.OPERATOR_ROLE(), operator.address)
  await escrow.grantRole(await escrow.REFUND_ROLE(), await refunds.getAddress())
  await refunds.grantRole(await refunds.ARBITER_ROLE(), arbiter.address)
  return { admin, treasury, buyer, seller, operator, arbiter, stranger, commissions, escrow, refunds }
}

describe('CommissionManager', () => {
  it('solo el administrador cambia la comisión y nunca sobre el tope', async () => {
    const { commissions, stranger } = await deploy()
    await expect(commissions.connect(stranger).setRate(SHOP, 500)).to.be.revertedWithCustomError(
      commissions,
      'AccessControlUnauthorizedAccount',
    )
    await expect(commissions.setRate(SHOP, 3001)).to.be.revertedWithCustomError(commissions, 'RateTooHigh')
    await expect(commissions.setRate(SHOP, 3000)).to.emit(commissions, 'RateChanged').withArgs(SHOP, 1000, 3000)
    expect(await commissions.commissionFor(SHOP, 999n)).to.equal(299n)
    expect(await commissions.commissionFor(id('OTRO'), 999n)).to.equal(0n)
  })
})

describe('PaymentEscrow', () => {
  const order = id('pedido-1')

  async function funded() {
    const world = await deploy()
    await world.escrow.connect(world.buyer).fund(order, world.seller.address, SHOP, { value: ONE })
    return world
  }

  it('rechaza depósitos vacíos, repetidos o a sí mismo', async () => {
    const { escrow, buyer, seller } = await deploy()
    const as = escrow.connect(buyer)
    await expect(as.fund(order, seller.address, SHOP)).to.be.revertedWithCustomError(escrow, 'InvalidAmount')
    await expect(as.fund(order, buyer.address, SHOP, { value: 1n })).to.be.revertedWithCustomError(escrow, 'InvalidParty')
    await expect(as.fund(order, ethers.ZeroAddress, SHOP, { value: 1n })).to.be.revertedWithCustomError(
      escrow,
      'InvalidParty',
    )
    await as.fund(order, seller.address, SHOP, { value: ONE })
    await expect(as.fund(order, seller.address, SHOP, { value: ONE })).to.be.revertedWithCustomError(
      escrow,
      'AlreadyExists',
    )
  })

  it('libera al vendedor menos la comisión y cada quien retira lo suyo', async () => {
    const { escrow, buyer, seller, treasury, stranger } = await funded()
    await expect(escrow.connect(stranger).release(order)).to.be.revertedWithCustomError(escrow, 'NotAllowed')
    await expect(escrow.connect(seller).release(order)).to.be.revertedWithCustomError(escrow, 'NotAllowed')
    await expect(escrow.connect(buyer).release(order))
      .to.emit(escrow, 'Released')
      .withArgs(order, (ONE * 9n) / 10n, ONE / 10n)
    await expect(escrow.connect(buyer).release(order)).to.be.revertedWithCustomError(escrow, 'InvalidState')
    await expect(escrow.connect(seller).withdraw()).to.changeEtherBalances(
      [seller, escrow],
      [(ONE * 9n) / 10n, -(ONE * 9n) / 10n],
    )
    await expect(escrow.connect(treasury).withdraw()).to.changeEtherBalance(treasury, ONE / 10n)
    await expect(escrow.connect(seller).withdraw()).to.be.revertedWithCustomError(escrow, 'NothingToWithdraw')
  })

  it('el operador puede confirmar la entrega', async () => {
    const { escrow, operator, seller } = await funded()
    await escrow.connect(operator).release(order)
    expect(await escrow.balanceOf(seller.address)).to.equal((ONE * 9n) / 10n)
  })

  it('un depósito en disputa no se libera sin pasar por reembolsos', async () => {
    const { escrow, buyer, seller, stranger } = await funded()
    await expect(escrow.connect(stranger).dispute(order)).to.be.revertedWithCustomError(escrow, 'NotAllowed')
    await escrow.connect(seller).dispute(order)
    await expect(escrow.connect(buyer).release(order)).to.be.revertedWithCustomError(escrow, 'InvalidState')
    await expect(escrow.connect(buyer).settleWithRefund(order, 1n)).to.be.revertedWithCustomError(
      escrow,
      'AccessControlUnauthorizedAccount',
    )
  })

  it('en pausa no entran ni se liberan fondos, pero lo acreditado se puede retirar', async () => {
    const { escrow, buyer, seller, stranger } = await funded()
    await escrow.connect(buyer).release(order)
    await expect(escrow.connect(stranger).pause()).to.be.revertedWithCustomError(escrow, 'AccessControlUnauthorizedAccount')
    await escrow.pause()
    await expect(
      escrow.connect(buyer).fund(id('pedido-2'), seller.address, SHOP, { value: 1n }),
    ).to.be.revertedWithCustomError(escrow, 'EnforcedPause')
    await expect(escrow.connect(seller).withdraw()).to.changeEtherBalance(seller, (ONE * 9n) / 10n)
  })

  it('no se puede retirar dos veces reentrando', async () => {
    const { escrow, buyer } = await deploy()
    const attacker = await ethers.deployContract('Reenterer', [await escrow.getAddress()])
    await escrow.connect(buyer).fund(order, await attacker.getAddress(), SHOP, { value: ONE })
    await escrow.connect(buyer).fund(id('otro'), await attacker.getAddress(), id('OTRO'), { value: ONE })
    await escrow.connect(buyer).release(order)
    await attacker.pull()
    expect(await attacker.blocked()).to.equal(true)
    expect(await ethers.provider.getBalance(await attacker.getAddress())).to.equal((ONE * 9n) / 10n)
    expect(await ethers.provider.getBalance(await escrow.getAddress())).to.equal(ONE + ONE / 10n)
  })
})

describe('RefundManager', () => {
  const order = id('pedido-9')

  async function funded() {
    const world = await deploy()
    await world.escrow.connect(world.buyer).fund(order, world.seller.address, SHOP, { value: ONE })
    return world
  }

  it('solo el comprador pide y solo quien arbitra decide, sin exceder lo pedido', async () => {
    const { refunds, buyer, seller, arbiter, stranger } = await funded()
    const reason = id('llego incompleto')
    await expect(refunds.connect(seller).request(order, 1n, reason)).to.be.revertedWithCustomError(refunds, 'NotPayer')
    await expect(refunds.connect(buyer).request(order, ONE + 1n, reason)).to.be.revertedWithCustomError(
      refunds,
      'InvalidAmount',
    )
    await refunds.connect(buyer).request(order, ONE / 2n, reason)
    await expect(refunds.connect(buyer).request(order, 1n, reason)).to.be.revertedWithCustomError(refunds, 'InvalidStatus')
    await expect(refunds.connect(stranger).approve(order, 1n)).to.be.revertedWithCustomError(
      refunds,
      'AccessControlUnauthorizedAccount',
    )
    await expect(refunds.connect(arbiter).approve(order, ONE)).to.be.revertedWithCustomError(refunds, 'InvalidAmount')
  })

  it('un reembolso parcial reparte el depósito y cobra comisión solo sobre lo vendido', async () => {
    const { escrow, refunds, buyer, seller, treasury, arbiter } = await funded()
    await refunds.connect(buyer).request(order, ONE / 2n, id('x'))
    await refunds.connect(arbiter).approve(order, ONE / 4n)
    const sold = ONE - ONE / 4n
    expect(await escrow.balanceOf(buyer.address)).to.equal(ONE / 4n)
    expect(await escrow.balanceOf(treasury.address)).to.equal(sold / 10n)
    expect(await escrow.balanceOf(seller.address)).to.equal(sold - sold / 10n)
    await expect(refunds.connect(arbiter).approve(order, 1n)).to.be.revertedWithCustomError(refunds, 'InvalidStatus')
  })

  it('un rechazo deja el depósito como estaba', async () => {
    const { escrow, refunds, buyer, arbiter } = await funded()
    await refunds.connect(buyer).request(order, ONE, id('x'))
    await expect(refunds.connect(arbiter).reject(order)).to.emit(refunds, 'Rejected')
    await escrow.connect(buyer).release(order)
  })
})

describe('OrderVerification', () => {
  it('guarda una constancia única que no se puede cambiar', async () => {
    const [admin, verifier, stranger] = await ethers.getSigners()
    const registry = await ethers.deployContract('OrderVerification', [admin.address])
    await registry.grantRole(await registry.VERIFIER_ROLE(), verifier.address)
    const order = id('pedido')
    await expect(registry.connect(stranger).record(order, id('datos'))).to.be.revertedWithCustomError(
      registry,
      'AccessControlUnauthorizedAccount',
    )
    await expect(registry.connect(verifier).record(order, ethers.ZeroHash)).to.be.revertedWithCustomError(registry, 'EmptyHash')
    await expect(registry.connect(verifier).record(order, id('datos'))).to.emit(registry, 'OrderRecorded')
    await expect(registry.connect(verifier).record(order, id('otros'))).to.be.revertedWithCustomError(
      registry,
      'AlreadyRecorded',
    )
    expect(await registry.matches(order, id('datos'))).to.equal(true)
    expect(await registry.matches(order, id('otros'))).to.equal(false)
    expect(await registry.matches(id('ninguno'), ethers.ZeroHash)).to.equal(false)
  })
})

describe('ReputationRegistry', () => {
  it('suma calificaciones, descuenta las ocultas y no admite duplicados', async () => {
    const [admin, reporter, stranger] = await ethers.getSigners()
    const registry = await ethers.deployContract('ReputationRegistry', [admin.address])
    await registry.grantRole(await registry.REPORTER_ROLE(), reporter.address)
    const subject = id('comercio')
    const as = registry.connect(reporter)
    await expect(registry.connect(stranger).rate(id('a'), subject, 5)).to.be.revertedWithCustomError(
      registry,
      'AccessControlUnauthorizedAccount',
    )
    await expect(as.rate(id('a'), subject, 0)).to.be.revertedWithCustomError(registry, 'InvalidStars')
    await expect(as.rate(id('a'), subject, 6)).to.be.revertedWithCustomError(registry, 'InvalidStars')
    await as.rate(id('a'), subject, 5)
    await as.rate(id('b'), subject, 2)
    await expect(as.rate(id('a'), subject, 1)).to.be.revertedWithCustomError(registry, 'AlreadyRated')
    expect(await registry.totalOf(subject)).to.deep.equal([7n, 2n])
    await as.setCounted(id('b'), false)
    await expect(as.setCounted(id('b'), false)).to.be.revertedWithCustomError(registry, 'NoChange')
    expect(await registry.totalOf(subject)).to.deep.equal([5n, 1n])
    await as.setCounted(id('b'), true)
    expect(await registry.totalOf(subject)).to.deep.equal([7n, 2n])
    await expect(as.setCounted(id('zz'), false)).to.be.revertedWithCustomError(registry, 'UnknownRating')
  })
})
