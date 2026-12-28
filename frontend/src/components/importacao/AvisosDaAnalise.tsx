/** A região existe sempre, para os leitores de tela anunciarem os avisos de uma releitura. */
export function AvisosDaAnalise({ avisos }: { avisos: string[] }) {
  return (
    <div role="status" className="avisos-da-analise">
      {avisos.length > 0 && (
        <div className="mensagem mensagem-aviso">
          <strong>Atenção neste arquivo</strong>
          <ul>
            {avisos.map((aviso, i) => (
              <li key={i}>{aviso}</li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}
