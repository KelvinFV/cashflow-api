// Único arquivo que importa o Recharts. Carregue sempre por useGraficos, nunca com um import direto.
import type { ReactNode } from 'react'
import { Bar, BarChart, CartesianGrid, Pie, PieChart, Tooltip, XAxis, YAxis } from 'recharts'
import type { Movimento } from '../../api/tipos'
import { abreviarCentavos, formatarCentavos, formatarSaldo } from '../../utils/dinheiro'
import { mesCurto, nomeDoMes } from '../../utils/meses'
import { formatarPorcentagem, type Fatia } from '../../utils/relatorios'

/**
 * Sem animação, o que também atende a quem pede menos movimento. Sem foco: os gráficos ficam fora do leitor de
 * tela e do teclado, que têm os mesmos números em texto.
 */
const COMUM = { responsive: true, accessibilityLayer: false, style: { width: '100%', height: '100%' } } as const
const MARCAS = { fill: 'var(--tinta-suave)', fontSize: 12 }

export function GraficoDeGastos({ fatias }: { fatias: Fatia[] }) {
  return (
    <PieChart {...COMUM}>
      <Pie
        data={fatias.map((fatia) => ({ ...fatia, fill: fatia.cor }))}
        dataKey="totalCentavos"
        nameKey="nome"
        innerRadius="66%"
        outerRadius="100%"
        startAngle={90}
        endAngle={-270}
        stroke="var(--superficie)"
        strokeWidth={2}
        rootTabIndex={-1}
        isAnimationActive={false}
      />
      <Tooltip
        isAnimationActive={false}
        // A dica passa por cima do total, que fica no centro.
        wrapperStyle={{ zIndex: 2 }}
        content={({ active, payload }) => {
          const fatia = payload[0]?.payload as Fatia | undefined
          return active && fatia ? (
            <Dica titulo={fatia.nome}>
              <p>
                {formatarCentavos(fatia.totalCentavos)}, {formatarPorcentagem(fatia.porcentagem)}
              </p>
            </Dica>
          ) : null
        }}
      />
    </PieChart>
  )
}

export function GraficoDaEvolucao({ meses }: { meses: Movimento[] }) {
  return (
    <BarChart {...COMUM} data={meses} margin={{ top: 8, right: 0, bottom: 0, left: 0 }} barGap={1} barCategoryGap="20%">
      <CartesianGrid vertical={false} stroke="var(--linha)" />
      <XAxis
        dataKey="mes"
        // Só "dez": com o ano, os nomes não cabem todos. O período completo está escrito acima do gráfico.
        tickFormatter={(mes: string) => mesCurto(mes).slice(0, 3)}
        tick={MARCAS}
        tickLine={false}
        axisLine={{ stroke: 'var(--borda)' }}
        minTickGap={2}
      />
      <YAxis width="auto" tickFormatter={abreviarCentavos} tick={MARCAS} tickLine={false} axisLine={false} />
      <Tooltip
        isAnimationActive={false}
        cursor={{ fill: 'var(--realce)', stroke: 'none' }}
        content={({ active, payload }) => {
          const movimento = payload[0]?.payload as Movimento | undefined
          return active && movimento ? (
            <Dica titulo={nomeDoMes(movimento.mes)}>
              <p>Receitas: {formatarCentavos(movimento.receitasCentavos)}</p>
              <p>Despesas: {formatarCentavos(movimento.despesasCentavos)}</p>
              <p>Saldo: {formatarSaldo(movimento.saldoCentavos)}</p>
            </Dica>
          ) : null
        }}
      />
      <Bar dataKey="receitasCentavos" fill="var(--grafico-receita)" radius={[2, 2, 0, 0]} maxBarSize={20} isAnimationActive={false} />
      <Bar dataKey="despesasCentavos" fill="var(--grafico-despesa)" radius={[2, 2, 0, 0]} maxBarSize={20} isAnimationActive={false} />
    </BarChart>
  )
}

function Dica({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <div className="grafico-dica">
      <strong>{titulo}</strong>
      {children}
    </div>
  )
}
