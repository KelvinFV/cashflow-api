import { Link } from 'react-router'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { Carregando, Vazio } from '../components/EstadoDaConsulta'
import { EvolucaoMensal } from '../components/painel/EvolucaoMensal'
import { GastosDoMes } from '../components/painel/GastosDoMes'
import { MaioresGastos } from '../components/painel/MaioresGastos'
import { OrcamentosNoPainel } from '../components/painel/OrcamentosNoPainel'
import { ResumoDoMes } from '../components/painel/ResumoDoMes'
import { SeletorDeMes } from '../components/SeletorDeMes'
import { useTemTransacoes } from '../hooks/consultas'
import { useGraficos } from '../hooks/useGraficos'
import { useMes } from '../hooks/useMes'

export function PainelPage() {
  const { mes, mudarMes } = useMes()
  const temTransacoes = useTemTransacoes()
  // Começa a baixar os gráficos junto com os dados, e não só depois deles.
  useGraficos()

  // Se esta consulta falhar, cada bloco ainda diz o que tem ou o que deu errado.
  const comecando = temTransacoes.data === false
  // Até a primeira resposta, os blocos já buscam os dados, mas escondidos: quem está começando os veria sumir.
  const esperando = !temTransacoes.isFetched

  return (
    <>
      <CabecalhoDaPagina titulo="Painel" descricao="Quanto entrou, quanto saiu e para onde foi.">
        <SeletorDeMes mes={mes} onMudar={mudarMes} />
      </CabecalhoDaPagina>

      {esperando && <Carregando />}
      <div className="painel-conteudo" hidden={esperando}>
        {comecando ? (
          <Vazio titulo="Nenhuma transação ainda">
            <p>O painel se monta sozinho a partir das suas transações. Traga o extrato do banco ou lance a primeira.</p>
            <div className="acoes-do-mes">
              <Link className="botao botao-primario" to="/importar">
                Importar um extrato
              </Link>
              <Link className="botao" to="/transacoes">
                Lançar uma transação
              </Link>
            </div>
          </Vazio>
        ) : (
          <ResumoDoMes mes={mes} />
        )}
        <div className="painel">
          {!comecando && (
            <>
              <GastosDoMes mes={mes} />
              <MaioresGastos mes={mes} />
              <EvolucaoMensal mes={mes} />
            </>
          )}
          <OrcamentosNoPainel mes={mes} />
        </div>
      </div>
    </>
  )
}
