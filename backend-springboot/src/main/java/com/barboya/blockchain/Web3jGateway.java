package com.barboya.blockchain;

import com.barboya.config.BlockchainProperties;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Bool;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint8;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthEstimateGas;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.utils.Numeric;

import java.io.IOException;
import java.math.BigInteger;
import java.util.List;
import java.util.Optional;

/** Llama a los contratos OrderVerification y ReputationRegistry con Web3j. */
class Web3jGateway implements ChainGateway {

    private final Web3j web3;
    private final Credentials credentials;
    private final RawTransactionManager transactions;
    private final BlockchainProperties settings;

    Web3jGateway(BlockchainProperties settings) {
        this.settings = settings;
        this.web3 = Web3j.build(new HttpService(settings.rpcUrl()));
        this.credentials = Credentials.create(settings.privateKey());
        this.transactions = new RawTransactionManager(web3, credentials, settings.chainId());
    }

    @Override
    public String send(ChainAnchor anchor) throws IOException {
        String contract = contract(anchor);
        String data = FunctionEncoder.encode(write(anchor));
        // Estimar primero hace visible un rechazo del contrato sin gastar nada
        EthEstimateGas gas = web3.ethEstimateGas(Transaction.createFunctionCallTransaction(
                credentials.getAddress(), null, null, null, contract, data)).send();
        if (gas.hasError()) {
            throw new IOException(gas.getError().getMessage());
        }
        BigInteger limit = gas.getAmountUsed().multiply(BigInteger.valueOf(12)).divide(BigInteger.TEN);
        BigInteger price = web3.ethGasPrice().send().getGasPrice();
        EthSendTransaction sent = transactions.sendTransaction(price, limit, contract, data, BigInteger.ZERO);
        if (sent.hasError()) {
            throw new IOException(sent.getError().getMessage());
        }
        return sent.getTransactionHash();
    }

    @Override
    public Optional<Boolean> result(String txHash) throws IOException {
        return web3.ethGetTransactionReceipt(txHash).send().getTransactionReceipt()
                .map(TransactionReceipt::isStatusOK);
    }

    @Override
    public boolean alreadyRecorded(ChainAnchor anchor) throws IOException {
        return switch (anchor.getKind()) {
            case ORDER_DELIVERED -> (Boolean) call(anchor, new Function("matches",
                    List.of(bytes(anchor.getRefHash()), bytes(anchor.getDataHash())),
                    List.of(new TypeReference<Bool>() { }))).getFirst().getValue();
            // ratingOf devuelve (subject, stars, counted)
            case RATING -> ((BigInteger) rating(anchor).get(1).getValue()).signum() > 0;
            case RATING_VISIBILITY -> rating(anchor).get(2).getValue().equals(anchor.getCounted());
        };
    }

    private List<Type> rating(ChainAnchor anchor) throws IOException {
        return call(anchor, new Function("ratingOf", List.of(bytes(anchor.getRefHash())), List.of(
                new TypeReference<Bytes32>() { }, new TypeReference<Uint8>() { }, new TypeReference<Bool>() { })));
    }

    private List<Type> call(ChainAnchor anchor, Function function) throws IOException {
        EthCall response = web3.ethCall(Transaction.createEthCallTransaction(
                        credentials.getAddress(), contract(anchor), FunctionEncoder.encode(function)),
                DefaultBlockParameterName.LATEST).send();
        if (response.hasError()) {
            throw new IOException(response.getError().getMessage());
        }
        List<Type> values = FunctionReturnDecoder.decode(response.getValue(), function.getOutputParameters());
        if (values.isEmpty()) {
            throw new IOException("El contrato no respondio: revisa su direccion");
        }
        return values;
    }

    private static Function write(ChainAnchor anchor) {
        return switch (anchor.getKind()) {
            case ORDER_DELIVERED -> new Function("record",
                    List.of(bytes(anchor.getRefHash()), bytes(anchor.getDataHash())), List.of());
            case RATING -> new Function("rate", List.of(bytes(anchor.getRefHash()), bytes(anchor.getDataHash()),
                    new Uint8(anchor.getStars())), List.of());
            case RATING_VISIBILITY -> new Function("setCounted",
                    List.of(bytes(anchor.getRefHash()), new Bool(anchor.getCounted())), List.of());
        };
    }

    private String contract(ChainAnchor anchor) {
        return anchor.getKind() == ChainAnchor.Kind.ORDER_DELIVERED
                ? settings.orderVerificationAddress() : settings.reputationAddress();
    }

    private static Bytes32 bytes(String hex) {
        return new Bytes32(Numeric.hexStringToByteArray(hex));
    }
}
