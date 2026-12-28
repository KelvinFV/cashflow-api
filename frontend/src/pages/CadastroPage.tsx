import { useState, type FormEvent } from 'react'
import { ErroApi } from '../api/erros'
import { auth } from '../api/recursos'
import { BotaoDeAcesso } from '../components/BotaoDeAcesso'
import { Campo } from '../components/Campo'
import { LinkDeAcesso } from '../components/LinkDeAcesso'
import { MensagemDeErro } from '../components/Mensagens'
import { MolduraDeAcesso } from '../components/MolduraDeAcesso'
import { useEntradaPorFormulario } from '../hooks/useAcesso'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { camposVazios } from '../utils/formularios'

export function CadastroPage() {
  const [nome, setNome] = useState('')
  const [email, setEmail] = useState('')
  const [senha, setSenha] = useState('')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['nome', 'email', 'senha'])
  const cadastro = useEntradaPorFormulario({
    enviar: auth.cadastrar,
    aoFalhar: (erro) => {
      // O único conflito do cadastro é o e-mail repetido, então a mensagem vai para o campo.
      if (erro instanceof ErroApi && erro.status === 409) conferir({ email: erro.message })
      else mostrarErroDaApi(erro)
    },
  })

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault()
    if (cadastro.bloqueado(evento)) return
    const vazios = camposVazios({
      nome: [nome, 'Informe o nome.'],
      email: [email, 'Informe o e-mail.'],
      senha: [senha, 'Informe a senha.'],
    })
    if (conferir(vazios)) cadastro.executar({ nome, email, senha })
  }

  return (
    <MolduraDeAcesso titulo="Criar cadastro">
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo rotulo="Nome" erro={erros.campos.nome}>
          {(atributos) => (
            <input
              {...atributos}
              autoComplete="name"
              maxLength={100}
              value={nome}
              onChange={(evento) => setNome(evento.target.value)}
            />
          )}
        </Campo>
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
        <Campo rotulo="Senha" dica="Pelo menos 8 caracteres." erro={erros.campos.senha}>
          {(atributos) => (
            <input
              {...atributos}
              type="password"
              autoComplete="new-password"
              value={senha}
              onChange={(evento) => setSenha(evento.target.value)}
            />
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <BotaoDeAcesso rotulo="Criar cadastro" enviando="Criando…" />
      </form>
      <p className="acesso-troca">
        Já tem cadastro? <LinkDeAcesso to="/entrar">Entrar</LinkDeAcesso>
      </p>
    </MolduraDeAcesso>
  )
}
