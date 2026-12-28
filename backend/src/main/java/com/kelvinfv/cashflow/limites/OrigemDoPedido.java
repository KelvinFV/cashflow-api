package com.kelvinfv.cashflow.limites;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * O único lugar que decide o endereço do cliente. Só confia em um cabeçalho se CABECALHO_DO_IP disser qual, e ele
 * precisa ser um que o proxy sobrescreve. X-Forwarded-For não serve: o proxy só acrescenta ao que o cliente mandou, e o
 * primeiro valor pode ser forjado. Os endereços nunca vão para o log.
 */
@Component
public class OrigemDoPedido {

    private static final Logger LOG = LoggerFactory.getLogger(OrigemDoPedido.class);

    private static final Pattern FORMATO = Pattern.compile("[0-9a-fA-F:.]{2,45}");

    /** Em IPv6, uma pessoa costuma receber um /64 inteiro e poderia trocar de endereço à vontade. */
    private static final int BYTES_DO_PREFIXO = 8;
    private static final int BYTES_DA_REDE = 6;

    private final String cabecalho;
    private final AtomicBoolean avisou = new AtomicBoolean();

    public OrigemDoPedido(LimitesProperties limites) {
        this.cabecalho = limites.cabecalhoDoIp() == null ? "" : limites.cabecalhoDoIp().strip();
    }

    public Origem de(HttpServletRequest requisicao) {
        String conexao = requisicao.getRemoteAddr();
        Origem daConexao = ler(conexao).orElseGet(() -> new Origem(conexao, false));
        if (cabecalho.isEmpty()) {
            return daConexao;
        }
        List<String> valores = Collections.list(requisicao.getHeaders(cabecalho));
        Optional<Origem> doCliente = valores.size() == 1 ? ler(valores.getFirst().strip()) : Optional.empty();
        if (doCliente.isEmpty() && avisou.compareAndSet(false, true)) {
            LOG.warn("O cabeçalho de CABECALHO_DO_IP não veio com um único IP válido. Nesses pedidos, só valem os "
                    + "tetos globais de tentativas. Este aviso aparece uma vez só.");
        }
        return doCliente.orElseGet(() -> new Origem(daConexao.endereco(), true));
    }

    /** O IPv4 inteiro, ou o /64 e o /48 do IPv6. Vazio se não for um IP. */
    private static Optional<Origem> ler(String texto) {
        // O formato vem antes: ofLiteral nunca consulta o DNS, mas aceita colchetes e nomes de interface.
        if (texto == null || !FORMATO.matcher(texto).matches()) {
            return Optional.empty();
        }
        InetAddress ip;
        try {
            ip = InetAddress.ofLiteral(texto);
        } catch (IllegalArgumentException erro) {
            return Optional.empty();
        }
        if (ip instanceof Inet6Address) {
            byte[] bytes = ip.getAddress();
            return Optional.of(new Origem(HexFormat.of().formatHex(bytes, 0, BYTES_DO_PREFIXO) + "/64",
                    HexFormat.of().formatHex(bytes, 0, BYTES_DA_REDE) + "/48", false));
        }
        // Recusa as formas abreviadas de IPv4, como "1.2". Um IPv4 escrito como IPv6 (::ffff:1.2.3.4) é aceito.
        return texto.contains(":") || texto.equals(ip.getHostAddress())
                ? Optional.of(new Origem(ip.getHostAddress(), false)) : Optional.empty();
    }
}
