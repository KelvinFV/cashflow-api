import { EXTRATOS_DE_EXEMPLO, PASTA_DOS_EXEMPLOS } from '../../utils/exemplos'

export function ExtratosDeExemplo() {
  return (
    <div className="exemplos">
      <p>
        <strong>Nesta visita, use os arquivos de exemplo, e não um extrato real.</strong> Baixe um deles e escolha-o abaixo.
      </p>
      <ul aria-label="Arquivos de exemplo">
        {EXTRATOS_DE_EXEMPLO.map(({ arquivo, descricao }) => (
          <li key={arquivo}>
            <a href={`${import.meta.env.BASE_URL}${PASTA_DOS_EXEMPLOS}/${arquivo}`} download={arquivo}>
              Baixar {arquivo}
            </a>
            <span>{descricao}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}
