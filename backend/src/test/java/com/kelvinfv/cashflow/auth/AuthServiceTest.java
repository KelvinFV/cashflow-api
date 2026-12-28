package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.kelvinfv.cashflow.apoio.RelogioAjustavel;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "ana@exemplo.test";
    private static final String HASH_FICTICIO = "hash-do-construtor";
    private static final String HASH_DA_ANA = "hash-da-ana";

    @Mock
    private UsuarioRepository usuarios;

    @Mock
    private CategoriaService categorias;

    @Mock
    private PasswordEncoder encoder;

    @Mock
    private TokenService tokens;

    private AuthService service;

    @BeforeEach
    void criarService() {
        when(encoder.encode(anyString())).thenReturn(HASH_FICTICIO);
        service = new AuthService(usuarios, new GravacaoDeUsuario(usuarios, categorias), encoder, tokens,
                new RelogioAjustavel());
    }

    @Test
    void deveCalcularBCryptComHashDoUsuarioQuandoSenhaErrada() {
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.of(ana()));

        recusa("senha-errada");

        verify(encoder, times(1)).matches("senha-errada", HASH_DA_ANA);
    }

    @Test
    void deveCalcularBCryptComHashFicticioQuandoEmailNaoExiste() {
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.empty());

        recusa("senha-errada");

        verify(encoder, times(1)).matches("senha-errada", HASH_FICTICIO);
    }

    @Test
    void deveRecusarEmailInexistenteMesmoSeOHashFicticioConferir() {
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.empty());
        when(encoder.matches(anyString(), anyString())).thenReturn(true);

        recusa("qualquer-senha");
    }

    /** O visitante gasta o mesmo tempo que um e-mail inexistente, e nem uma senha que conferisse abriria a conta. */
    @Test
    void deveTratarOVisitanteComoEmailInexistente() {
        Usuario visitante = Usuario.visitante(RelogioAjustavel.INICIO);
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.of(visitante));
        when(encoder.matches(anyString(), anyString())).thenReturn(true);

        recusa("!");

        verify(encoder, times(1)).matches("!", HASH_FICTICIO);
    }

    @Test
    void deveRecusarSenhaAcimaDe72BytesSemCompararComOHashDoUsuario() {
        String longa = "é".repeat(36) + "a";
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.of(ana()));
        when(encoder.matches(longa, HASH_FICTICIO)).thenReturn(true);

        recusa(longa);

        verify(encoder, times(1)).matches(longa, HASH_FICTICIO);
    }

    @Test
    void deveEmitirTokenQuandoCredenciaisConferem() {
        TokenService.Token token = new TokenService.Token("token", Instant.parse("2031-03-10T13:00:00Z"));
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.of(ana()));
        when(encoder.matches("senha-certa", HASH_DA_ANA)).thenReturn(true);
        when(tokens.emitir(any())).thenReturn(token);

        AutenticacaoResponse resposta = service.entrar(new LoginRequest(EMAIL, "senha-certa"));

        assertThat(resposta.token()).isEqualTo("token");
        assertThat(resposta.expiraEm()).isEqualTo(token.expiraEm());
        assertThat(resposta.usuario().email()).isEqualTo(EMAIL);
    }

    @Test
    void naoDeveTratarOutroErroDeIntegridadeComoEmailRepetido() {
        DataIntegrityViolationException outro = new DataIntegrityViolationException("outra restrição");
        when(usuarios.buscarPorEmail(EMAIL)).thenReturn(Optional.empty());
        when(usuarios.saveAndFlush(any())).thenThrow(outro);

        assertThatThrownBy(() -> service.cadastrar(new CadastroRequest("Ana", EMAIL, "senha-ficticia")))
                .isSameAs(outro);
        verifyNoInteractions(tokens);
    }

    @Test
    void naoDeveExporSenhaNoToStringDosPedidos() {
        assertThat(new CadastroRequest("Ana", EMAIL, "senha-secreta").toString()).doesNotContain("senha-secreta");
        assertThat(new LoginRequest(EMAIL, "senha-secreta").toString()).doesNotContain("senha-secreta");
    }

    private void recusa(String senha) {
        assertThatThrownBy(() -> service.entrar(new LoginRequest(EMAIL, senha)))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(tokens);
    }

    private static Usuario ana() {
        return new Usuario("Ana", EMAIL, HASH_DA_ANA, RelogioAjustavel.INICIO);
    }
}
