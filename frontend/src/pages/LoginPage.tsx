import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { auth } from '../api/recursos'
import { iniciarSessao } from '../api/sessao'
import { Campo } from '../components/Campo'
import { MensagemDeErro } from '../components/Mensagens'
import { MolduraDeAcesso } from '../components/MolduraDeAcesso'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { useSessao } from '../hooks/useSessao'
import { camposVazios } from '../utils/formularios'

export function LoginPage() {
  const { expirou } = useSessao()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['email', 'senha'])
  const login = useAcao({ enviar: auth.entrar, aoConcluir: iniciarSessao, aoFalhar: mostrarErroDaApi })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const vazios = camposVazios({ email: [email, 'Informe o e-mail.'] })
    // Senha não é aparada: espaços fazem parte dela.
    if (!senha) vazios.senha = 'Informe a senha.'
    if (conferir(vazios)) login.executar({ email, senha })
  }

  return (
    <MolduraDeAcesso titulo="Entrar">
      {expirou && (
        <p role="status" className="mensagem mensagem-aviso">
          Sua sessão expirou. Entre de novo para continuar.
        </p>
      )}
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo rotulo="E-mail" erro={erros.campos.email}>
          {(atributos) => (
            <input
              {...atributos}
              type="email"
              autoComplete="username"
              value={email}
              onChange={(evento) => setEmail(evento.target.value)}
            />
          )}
        </Campo>
        <Campo rotulo="Senha" erro={erros.campos.senha}>
          {(atributos) => (
            <input
              {...atributos}
              type="password"
              autoComplete="current-password"
              value={senha}
              onChange={(evento) => setSenha(evento.target.value)}
            />
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <button type="submit" className="botao botao-primario botao-largo" disabled={login.enviando}>
          {login.enviando ? 'Entrando…' : 'Entrar'}
        </button>
      </form>
      <p className="acesso-troca">
        Ainda não tem cadastro? <Link to="/cadastro">Criar cadastro</Link>
      </p>
    </MolduraDeAcesso>
  )
}
