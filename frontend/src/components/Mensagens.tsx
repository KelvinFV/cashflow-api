/** Erro de uma ação. Fica fora da tela enquanto não há mensagem. */
export function MensagemDeErro({ children }: { children?: string }) {
  return children ? (
    <p role="alert" className="mensagem mensagem-erro">
      {children}
    </p>
  ) : null
}

/** Resultado de uma ação. A região existe sempre, para os leitores de tela anunciarem a mudança. */
export function MensagemDeSucesso({ children }: { children?: string }) {
  return <div role="status">{children && <p className="mensagem mensagem-sucesso">{children}</p>}</div>
}
