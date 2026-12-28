import { useState, type FormEvent } from 'react'
import { auth } from '../api/recursos'
import { BotaoDeAcesso } from '../components/BotaoDeAcesso'
import { Campo } from '../components/Campo'
import { LinkDeAcesso } from '../components/LinkDeAcesso'
import { MensagemDeErro } from '../components/Mensagens'
import { MolduraDeAcesso } from '../components/MolduraDeAcesso'
import { useEntradaPorFormulario } from '../hooks/useAcesso'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { useSessao } from '../hooks/useSessao'
import { camposVazios } from '../utils/formularios'

export function LoginPage() {
  const { expirou } = useSessao()
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['email', 'senha'])
  const login = useEntradaPorFormulario({ enviar: auth.entrar, aoFalhar: mostrarErroDaApi })

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    if (login.bloqueado(evento)) return
    const vazios = camposVazios({ email: [email, 'Informe o e-mail.'] })
    // Senha não é aparada: espaços fazem parte dela.
    if (!senha) vazios.senha = 'Informe a senha.'
    if (conferir(vazios)) login.executar({ email, senha })
  }

  return (
    <MolduraDeAcesso
      titulo="Entrar"
      aviso={
        expirou && (
          <p role="status" className="mensagem mensagem-aviso">
            {expirou === 'visita'
              ? 'Sua visita terminou, e os dados fictícios dela não ficam guardados. Você pode começar outra, com dados novos.'
              : 'Sua sessão expirou. Entre de novo para continuar.'}
          </p>
        )
      }
    >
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
        <BotaoDeAcesso rotulo="Entrar" enviando="Entrando…" />
      </form>
      <p className="acesso-troca">
        Ainda não tem cadastro? <LinkDeAcesso to="/cadastro">Criar cadastro</LinkDeAcesso>
      </p>
    </MolduraDeAcesso>
  )
}
