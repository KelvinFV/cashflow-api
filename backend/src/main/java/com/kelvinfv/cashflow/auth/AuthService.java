package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cadastro e login não abrem transação própria de propósito: o cálculo do BCrypt (lento) não deve
 * segurar uma conexão do pool. As escritas do cadastro têm transação própria em GravacaoDeUsuario.
 */
@Service
public class AuthService {

    /** O BCrypt ignora o que passa de 72 bytes. */
    static final int MAXIMO_BYTES_SENHA = 72;

    private static final String EMAIL_REPETIDO = "Já existe um cadastro com este e-mail.";

    private final UsuarioRepository usuarios;
    private final GravacaoDeUsuario gravacao;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Clock clock;
    private final String hashFicticio;

    public AuthService(UsuarioRepository usuarios, GravacaoDeUsuario gravacao, PasswordEncoder encoder,
            TokenService tokens, Clock clock) {
        this.usuarios = usuarios;
        this.gravacao = gravacao;
        this.encoder = encoder;
        this.tokens = tokens;
        this.clock = clock;
        this.hashFicticio = encoder.encode(UUID.randomUUID().toString());
    }

    static String normalizarEmail(String email) {
        return email == null ? null : Textos.aparar(email).toLowerCase(Locale.ROOT);
    }

    public AutenticacaoResponse cadastrar(CadastroRequest pedido) {
        if (usuarios.buscarPorEmail(pedido.email()).isPresent()) {
            throw new ConflitoException(EMAIL_REPETIDO);
        }
        Usuario usuario = new Usuario(pedido.nome(), pedido.email(), encoder.encode(pedido.senha()),
                clock.instant().truncatedTo(ChronoUnit.MICROS));
        try {
            gravacao.gravar(usuario);
        } catch (DataIntegrityViolationException erro) {
            // Dois cadastros simultâneos passam pela checagem acima; quem decide é o índice único.
            if (Violacoes.da(erro, "uk_usuarios_email")) {
                throw new ConflitoException(EMAIL_REPETIDO);
            }
            throw erro;
        }
        return autenticar(usuario);
    }

    public AutenticacaoResponse entrar(LoginRequest pedido) {
        // Senha acima do limite seria truncada pelo BCrypt e poderia coincidir, então nunca é aceita.
        boolean senhaCabe = pedido.senha().getBytes(StandardCharsets.UTF_8).length <= MAXIMO_BYTES_SENHA;
        // Visitante não tem senha. Tratado como inexistente, também gasta o mesmo tempo no BCrypt.
        Optional<Usuario> usuario = usuarios.buscarPorEmail(pedido.email())
                .filter(encontrado -> senhaCabe && !encontrado.isVisitante());
        // Sempre calcula um BCrypt, para o tempo de resposta não revelar se o e-mail existe.
        boolean confere = encoder.matches(pedido.senha(), usuario.map(Usuario::getSenhaHash).orElse(hashFicticio));
        if (usuario.isEmpty() || !confere) {
            throw new BadCredentialsException("Credenciais inválidas");
        }
        return autenticar(usuario.get());
    }

    @Transactional(readOnly = true)
    public UsuarioResponse buscar(Long usuarioId) {
        return usuarios.findById(usuarioId)
                .map(UsuarioResponse::de)
                .orElseThrow(() -> new InsufficientAuthenticationException("O usuário do token não existe mais"));
    }

    public AutenticacaoResponse autenticar(Usuario usuario) {
        TokenService.Token token = tokens.emitir(usuario);
        return new AutenticacaoResponse(token.valor(), token.expiraEm(), UsuarioResponse.de(usuario));
    }
}
