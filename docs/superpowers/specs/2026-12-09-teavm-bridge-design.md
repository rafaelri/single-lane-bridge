# Single-Lane Bridge em TeaVM — Design

Data: 2026-12-09

## Intenção

Esta é uma reescrita do zero do exercício da ponte de uma só faixa no navegador,
trocando o CheerpJ pelo TeaVM. Os alunos escrevem uma única classe Java,
`DefaultTrafficController`, usando apenas Java básico mais `synchronized`, `wait`
e `notify`/`notifyAll`. Eles a veem conduzir uma simulação da ponte na hora, e
o trabalho fica salvo no navegador. A reescrita torna o exercício totalmente
autoral:

- sem o pacote `se.chalmers.cse`;
- sem os sprites originais;
- sem reaproveitar a lógica de movimento dos carros nem a da ponte.

A versão anterior em CheerpJ (`../single-lane-bridge`, branch `cheerpj-port`)
foi aceita como funcional. Este projeto a substitui e não se apoia no código dela.
As lições dela são aproveitadas (veja "Lições aproveitadas").

## Objetivos

- **Client-side, hospedagem estática.** Totalmente client-side e hospedado como
  arquivos estáticos no GitHub Pages, com deploy pelo GitHub Actions.
- **Uma página.** Um editor de código Java (CodeMirror 6, com destaque de sintaxe
  Java) mostrando `DefaultTrafficController`, ao lado da simulação em execução,
  com uma área de status/saída embaixo.
- **Rebuild ao editar.** Editar dispara um rebuild cerca de 1,5 s depois que a
  digitação para. Um build bem-sucedido reinicia a simulação com o novo
  controlador.
- **Salvo no navegador.** O código do aluno é salvo no navegador e restaurado na
  próxima visita. Ele é salvo mesmo quando não compila.
- **Regras aplicadas com rigor.** Qualquer coisa fora das classes e membros
  permitidos (em especial `java.util.concurrent`, reflection, `System.exit`,
  `Thread.stop`/`suspend`, criação de threads) é rejeitada com uma mensagem que
  identifica o culpado.
- **Visual.**
  - A estrada e a ponte são desenhadas com formas simples de canvas.
  - Os carros são o glifo `car-side` do Font Awesome Free: vermelhos para carros
    indo para a direita, azuis para carros indo para a esquerda, cada um
    espelhado para ficar virado no sentido em que anda.

## Fora do escopo

- Compilação no servidor, contas, submissão ou correção.
- Editar qualquer arquivo além de `DefaultTrafficController`.
- Modo de execução desktop/JVM para os alunos.
- Proteger o código do app. Ele é público no Pages e simplesmente não aparece na
  UI.

## Anti-objetivos (uma falha mesmo que funcione)

- Os alunos precisarem ler ou entender o código da simulação.
- Uma construção proibida escapar, seja por nome totalmente qualificado, import
  com curinga ou membro de uma classe permitida.
- O trabalho do aluno se perder ao recarregar, num build com falha ou numa
  leitura com falha.
- Um bug do aluno (deadlock, busy loop, enxurrada de println, `while(true)` num
  construtor) congelar o editor ou exigir recarregar a página para se recuperar.
- Qualquer vestígio do projeto antigo: o namespace `se.chalmers`, seus sprites,
  ou seu código de movimento e coordenadas.

## Restrições

- **Local.** Um repositório novo e separado em
  `/home/cesar/fccpd/single-lane-bridge/single-lane-bridge-teavm` (com seu
  próprio `git init`, não uma branch).
- **TeaVM.** Usar a versão atual do TeaVM com o backend **JavaScript**. É nele
  que o suporte a green threads para `Thread`, `synchronized`, `wait`/`notify` e
  `Thread.sleep` está mais maduro.
- **Toolchain.** JDK 17 + Maven já estão instalados em `~/.local/opt`
  (`. ~/.local/opt/env.sh`). O CI usa `actions/setup-java` com Temurin 17.
- **Licenças.**
  - TeaVM: Apache-2.0. ECJ: EPL-2.0. CodeMirror: MIT.
  - Font Awesome Free: ícones CC BY 4.0, fonte SIL OFL. O rodapé da página traz
    a linha de atribuição "Car icon: Font Awesome Free (CC BY 4.0)".
- **Limites do GitHub Pages.** Apenas arquivos estáticos e sem headers
  customizados, portanto sem COOP/COEP e sem `SharedArrayBuffer`. O design não
  pode depender deles.
- **Tetos de desempenho (decisão do usuário).** A primeira visita baixa no
  máximo cerca de 30 MB, e cada rebuild leva no máximo cerca de 10 s. Passar de
  qualquer um deles significa parar e reportar, não seguir em frente.
- **Navegadores (decisão do usuário).** As versões atuais de Chrome, Edge e
  Firefox precisam funcionar. Safari é best-effort. Isso permite reaproveitar
  partes do playground do TeaVM mesmo que exijam WebAssembly GC.
- **Nível de Java do aluno (decisão do designer).** Mirar na sintaxe de Java 17
  (`var`, switch expressions, text blocks) se o ECJ, o checker e o TeaVM no
  navegador lidarem com o bytecode resultante. Por exemplo, a concatenação de
  strings precisa ou evitar `StringConcatFactory` ou ter esse bootstrap
  explicitamente permitido. Caso contrário, usar source/target Java 8 e dizer
  isso no template. Records, enums, lambdas e `assert` continuam rejeitados em
  qualquer caso.
- **Repositório e deploy.** Um repo git local mais um workflow de deploy. O
  usuário cria o repo no GitHub e faz o push. O builder nunca faz push.
- **Verificação (decisão do usuário).** Um Chromium headless (Playwright, no
  nível do usuário, sem sudo) pode ser instalado no WSL para smoke tests
  automatizados no navegador, inclusive o do spike. Ao usuário só se pede uma
  verificação final.

## Abordagens consideradas

1. **Compilador e TeaVM rodando ambos no navegador (escolhida).** Cada build:
   - compila o código do aluno para bytecode;
   - faz a checagem;
   - faz o TeaVM (ele próprio compilado para JS) traduzir o app mais a classe do
     aluno num programa JS novo, que então é executado.

   O playground online do TeaVM mostra que o pipeline funciona. O custo é um
   download inicial grande e builds que levam alguns segundos.
2. **Uma JVM/interpretador de bytecode no navegador (ex.: Doppio).** Rejeitada:
   não tem manutenção, é da era do Java 8 e não é TeaVM.
3. **Nosso próprio tradutor de Java restrito para JS.** Rejeitada: teríamos que
   manter um compilador, e os alunos veriam um comportamento que não é de Java.

Dentro da abordagem 1, **o compilador é o ECJ**, por sugestão do usuário. Sua API
em memória (`org.eclipse.jdt.internal.compiler.Compiler` com um
`INameEnvironment` e unidades de compilação em memória) não precisa de sistema
de arquivos, e o projeto anterior provou que o ECJ compila corretamente o código
do aluno contra um conjunto restrito de classes. **Alternativa:** se não for
possível fazer o ECJ rodar sobre a biblioteca de classes do TeaVM, usar o javac,
como faz o playground do TeaVM. Nada fora do componente "compilador" depende
dessa escolha.

## Design

### Arquitetura: página + dois Web Workers

```
index.html (main thread: never runs student code; paints the canvas)
 ├─ CodeMirror editor, status line, output panel, Reset, Add Left / Add Right
 ├─ Builder worker  (long-lived; TeaVM-compiled Java: ECJ + checker + TeaVM compiler)
 │     in:  { generation, source }
 │     out: { generation, ok, messages, js }   (js = simulation program incl. student class)
 └─ Simulation worker  (one per successful build; terminated on rebuild)
       runs the generated JS; owns the car model and threads; draws nothing
       in:  "add-left" / "add-right"
       out: frame state each tick (car id, direction, x, lane, crashed?),
            output lines (println), status (e.g. crash detected)
```

Rodar a simulação num **worker** que só envia o estado dos frames é decisão do
designer. A página desenha esses frames num `<canvas>` comum com a fonte do
carro, o que evita o suporte desigual dos navegadores a OffscreenCanvas e a
fontes dentro de workers. Isso também atende ao anti-objetivo de "nunca congelar
o editor":

- Um busy loop ou deadlock só trava aquele worker.
- Reiniciar é `worker.terminate()` seguido de iniciar um novo, então nenhuma
  thread órfã sobrevive a um rebuild.
- Um construtor que nunca retorna só trava o worker de simulação, nunca o
  builder.

### Pipeline de build (builder worker)

1. **Compilar** com o ECJ, gerando bytecode Java 8. Ele compila contra um
   conjunto de classes "API" em memória:
   - a allowlist;
   - os extras de que o compilador precisa para resolver tipos (ex.:
     `java/lang/Class`, `CloneNotSupportedException`, `NumberFormatException`,
     `Enum`, `AutoCloseable`), para que o aluno receba um erro legível em vez de
     "indirectly referenced" na linha 1;
   - a interface `TrafficController` do app.

   Os erros de compilação são devolvidos com os números de linha.
2. **Checagem de bytecode** em cada classe gerada. Ela lê o constant pool e
   rejeita qualquer classe referenciada (constantes de classe, descritores de
   campo/método, assinaturas genéricas) que não esteja na allowlist. **Regras
   por membro** valem para `java.lang.Thread` e `java.lang.System` (lição da
   revisão do CheerpJ):
   - `Thread`: apenas `currentThread`, `sleep`, `getName`, mais os métodos de
     `Object`. Sem `<init>`, `start`, `stop`, `suspend`, `resume`, `join` ou
     `enumerate`.
   - `System`: apenas `out`, `err`, `currentTimeMillis`, `nanoTime`,
     `identityHashCode`, `arraycopy`, `lineSeparator`.

   As mensagens têm a forma `Not allowed: java.lang.Thread.stop`.
3. **Traduzir:** o TeaVM no navegador compila as classes do app mais as classes
   do aluno num único programa JS.
4. **Robustez.**
   - Qualquer `Throwable` dentro do pipeline vira um build com falha e uma
     mensagem, então o status nunca fica preso em "Building…".
   - Resultados marcados com uma geração antiga são descartados, e um build
     antigo na fila é pulado antes de começar.

### Allowlist (classes)

`Object, String, StringBuilder, CharSequence, Comparable, Number, Integer,
Long, Short, Byte, Character, Boolean, Float, Double, Math, System (membros
restritos), Thread (membros restritos), Runnable, Throwable, Exception,
RuntimeException, Error, InterruptedException, IllegalStateException,
IllegalArgumentException, IllegalMonitorStateException, ArithmeticException,
IndexOutOfBoundsException, ArrayIndexOutOfBoundsException,
NullPointerException, NumberFormatException, CloneNotSupportedException,
Override` (todas de `java.lang`), mais `java.io.PrintStream`,
`java.io.Serializable` e a `TrafficController` do app.
`DefaultTrafficController` e suas classes aninhadas são sempre permitidas.
Outras classes de nível superior no arquivo são rejeitadas com "Only nested
classes are allowed: <name>".

### Código do app (escrito do zero)

- **Pacote:** `bridge` (decisão do designer: curto e neutro). A classe do aluno
  é `bridge.DefaultTrafficController` e a interface é
  `bridge.TrafficController`:

```java
public interface TrafficController {
    void enterLeft() throws InterruptedException;   // car heading right reaches the bridge
    void leaveRight() throws InterruptedException;  // ...and leaves it
    void enterRight() throws InterruptedException;  // car heading left reaches the bridge
    void leaveLeft() throws InterruptedException;   // ...and leaves it
}
```

- **Template** mostrado aos alunos novos: os quatro métodos vazios mais um
  comentário com as regras (construções permitidas; nada de busy-waiting; a
  saída de println aparece no painel abaixo).
- **Modelo da estrada (novo):**
  - Duas faixas chegam de cada lado e se fundem numa ponte de uma só faixa no
    meio, desenhadas como formas preenchidas: grama, asfalto, marcações de
    faixa, tabuleiro da ponte e guarda-corpos.
  - Cada carro é um `Runnable` executado em sua própria `Thread`, avançando a
    intervalos fixos (ticks). Ele avança sua posição, mantém uma distância
    mínima do carro à frente na mesma faixa, chama `enter…` uma vez quando a
    frente chega à ponte e chama `leave…` uma vez quando a traseira sai dela.
  - Os carros somem depois de sair do canvas.
  - **Detecção de colisão** (decisão do designer, como feedback para os
    alunos): se houver carros dos dois sentidos na ponte ao mesmo tempo, eles
    são desenhados com um destaque de alerta e o status informa
    "Collision: cars from both sides on the bridge".
- **Exceções do controlador:**
  - `InterruptedException` encerra o carro.
  - Qualquer outra exceção encerra aquele carro e imprime
    `Car stopped: controller threw <exception>` na saída.
- **Glifo do carro:** o glifo `car-side` (solid) do Font Awesome Free, desenhado
  com `fillText` pela página no seu canvas, depois de `document.fonts.load`. Os
  carros vermelhos são espelhados para ficarem virados para a direita e os azuis
  ficam virados para a esquerda.
- **Botões:** "Add Left" cria um carro vermelho na borda esquerda indo para a
  direita, e "Add Right" cria um carro azul na borda direita indo para a
  esquerda.

### Saída

- O worker de simulação envia as linhas de `System.out`/`System.err` para a
  página.
- A página as acrescenta ao painel de saída em **lotes**: no máximo um flush
  pendente por animation frame. O painel é limitado a cerca de 100 mil
  caracteres, e o texto mais antigo é descartado primeiro.
- A saída de um worker encerrado é ignorada.

### Persistência

- `localStorage["single-lane-bridge.source"]` guarda o texto do aluno, salvo a
  cada edição (com debounce).
- Se o storage estiver indisponível (qualquer acesso a `localStorage` lança
  exceção), o editor mostra o template e o status diz "Your browser is blocking
  storage — your work will not be saved". O salvamento é desativado nessa
  sessão, e não há cópia de backup porque não existe nada legível para
  guardar. Caso contrário, um valor armazenado é sempre uma string e é mostrado
  como está.
- **Reset** (depois de uma caixa de confirmação) restaura o template.

### Página e layout

```
+------------------------------------------------------------------+
| DefaultTrafficController.java  | [canvas: road + bridge + cars]  |
|  (CodeMirror, Java)            |                                 |
|                                |   [Add Left]      [Add Right]   |
+------------------------------------------------------------------+
| ✔ Built 14:02:11 — simulation restarted                 [Reset]  |
| output / compile errors                                          |
+------------------------------------------------------------------+
| Car icon: Font Awesome Free (CC BY 4.0) · Built with TeaVM        |
+------------------------------------------------------------------+
```

- **Textos de status:**
  - `Building…`
  - `✔ Built HH:MM:SS — simulation restarted`
  - `✘ Not built — previous version still running` (ou `— no controller
    running yet` antes do primeiro build bem-sucedido)
- **Inicialização:**
  - Carregar o código salvo (ou o template).
  - Mostrar um indicador de carregamento enquanto o builder worker inicializa e
    busca seus recursos.
  - Fazer um build. Até lá, a simulação roda com um controlador no-op de um
    bundle pré-compilado, para que a página possa ser usada imediatamente.

### Build e hospedagem

- **Maven multimódulo (ou um único módulo com duas execuções do TeaVM):**
  - **sim:** o app mais a interface e o template, código Java 17.
  - **builder:** o ECJ, o checker e o compilador TeaVM, compilados pelo TeaVM
    em `builder.js`.

  O build também gera o bundle de recursos de que o TeaVM no navegador precisa:
  a classlib do TeaVM, as classes do app e o conjunto de classes API.
- **Site estático:** `web/index.html`, um bundle do CodeMirror (módulo ES
  pré-compilado de uma CDN, ou vendorizado), `builder.js` e seus recursos, e o
  `sim.js` no-op pré-compilado.
- **Servidor local:** um servidor estático local com suporte a HTTP Range.
  Reaproveitar a ideia do projeto anterior, reescrita.
- **CI:** um workflow do GitHub Actions faz o build e o deploy no Pages. A
  página funciona sob um caminho base `/<repo>/` (apenas URLs relativas).
- **Cache:** os arquivos de recursos levam um hash de conteúdo ou uma versão no
  nome, para que alunos que voltam ao site nunca misturem um conjunto de API
  antigo com um checker novo (lição da revisão do CheerpJ).

### Lições aproveitadas da versão em CheerpJ

- Compilar contra um conjunto restrito de classes, com extras para erros
  legíveis, e rodar a checagem de bytecode por cima.
- Regras por membro para `Thread` e `System`.
- Nunca deixar um build lançar exceção para fora do pipeline. Descartar
  gerações antigas.
- Limitar a taxa de saída enviada à UI.
- Versionar os recursos em cache.
- Nunca sobrescrever o trabalho salvo depois de uma leitura com falha (aqui: se
  o storage estiver indisponível, nunca gravar).

## Deixado para o builder

- **Spike primeiro (um gate de go/no-go)**, dentro de um worker, num servidor
  local, no Chromium headless, e depois confirmado pelo usuário no próprio
  navegador:
  - (a) o ECJ compila uma string de código para bytecode sob o TeaVM;
  - (b) o TeaVM no navegador traduz o app mais essa classe para JS, que roda e
    faz `wait`/`notify` entre duas threads.

  Se (a) falhar, recorrer ao javac (como no playground do TeaVM). Se (b) for
  inviável ou estourar os tetos de desempenho, parar e reportar. Registrar o
  tamanho do download e os tempos do primeiro build e dos seguintes.
- Como o TeaVM no navegador obtém sua classlib e seus recursos (formato e
  carregamento), e se os módulos do playground do TeaVM devem ser reaproveitados
  diretamente.
- Geometria exata, cores, velocidades, distâncias e taxa de ticks da estrada e
  dos carros. Precisam ser visivelmente novas, não as coordenadas antigas.
- Se o CodeMirror será vendorizado ou carregado de uma CDN.
- Marcadores de erro inline no editor (opcional).
- Estratégia de testes para as partes em Java puro (checker, pipeline, modelo
  dos carros) na JVM com JUnit. As partes de navegador rodam como smoke tests
  com Playwright no Chromium headless.
