# Single-Lane Bridge em TeaVM — Plano de implementação

> **Para workers agênticos:** SUB-SKILL OBRIGATÓRIA: use superpowers:subagent-driven-development (recomendado) ou superpowers:executing-plans para implementar este plano tarefa por tarefa. Os passos usam a sintaxe de checkbox (`- [ ]`) para acompanhamento.

**Objetivo:** Uma página web estática em que os alunos editam `bridge.DefaultTrafficController`. No navegador, a classe é compilada com javac e TeaVM, conferida contra uma allowlist rígida e executada num Web Worker que conduz uma simulação da ponte escrita do zero. A página desenha a simulação num canvas.

**Arquitetura:**
- A página (JS puro) contém um editor CodeMirror, o desenhista do canvas, o painel de saída e o storage.
- Um **builder worker** de longa duração usa o teavm-javac (javac 21 + TeaVM 0.17, pré-compilado como `compiler.wasm`):
  - compila o código do aluno contra `sim.jar`;
  - roda o nosso checker de bytecode (Java compilado pelo TeaVM em `checker.js`) sobre a saída do javac;
  - pede ao TeaVM que gere um programa Wasm GC com a classe principal `bridge.sim.Main`.
- Um **worker de simulação**, iniciado do zero a cada build bem-sucedido, executa esse programa e envia frames e saída para a página.

**Stack técnica:**
- Java 17 (Maven) e JUnit 5.10.2.
- TeaVM 0.17.0: o plugin Maven compila o checker. Os artefatos do teavm-javac são vendorizados de `https://teavm.org/playground/`.
- CodeMirror 6 via esm.sh.
- Font Awesome Free 6 (`fa-solid-900.woff2`, vendorizado).
- Playwright para Python (Chromium headless) para os testes no navegador.
- GitHub Actions + Pages.

**Spec:** `docs/superpowers/specs/2026-12-09-teavm-bridge-design.md`

## Decisões deste plano contrárias à spec (registradas de antemão)

1. **Reaproveitar o teavm-javac em vez de construir o nosso.** A spec prefere o ECJ, tem como alternativa "usar o javac, como faz o playground do TeaVM" e deixa para o builder "se os módulos do playground do TeaVM devem ser reaproveitados diretamente".
   - O teavm-javac expõe a API em memória que a spec queria do ECJ: `addSourceFile`, `addJarFile`, `compile`, `listOutputFiles`/`getOutputFile`, `generateWebAssembly`.
   - Ele tem cerca de 6,7 MB no total, bem abaixo do teto de 30 MB.
   - Montar ECJ + TeaVM no navegador por conta própria seria duplicá-lo.
2. **A simulação gerada é Wasm GC, não JS.** O teavm-javac só gera Wasm GC. O TeaVM suporta corrotinas (threads, `synchronized`, `wait`/`notify`) em Wasm GC desde a 0.13. As versões atuais de Chrome, Edge e Firefox suportam Wasm GC, o que bate com a decisão do usuário sobre navegadores. O gate da Tarefa 2 prova que funciona.
3. **A aplicação das regras fica só com o checker de bytecode.** Os alunos compilam contra o SDK completo. O conjunto restrito de compilação da spec existia para barrar classes proibidas e para dar erros legíveis. O checker as barra (no nível de classe e de membro), e sua mensagem identifica o culpado ("Not allowed: java.util.concurrent.Semaphore"), o que é mais legível do que um erro de compilação. Com isso, o problema do "indirectly referenced" não tem como ocorrer.
4. **Sem bundle de simulação no-op pré-compilado.** Na inicialização, a própria página desenha a estrada vazia e faz logo o build do código salvo. O custo é não ter carros durante os poucos segundos do primeiro build. A economia é um segundo pipeline de build TeaVM Wasm GC no Maven.

Essas decisões entram no ledger do executor como linhas `Plan: Ruling: …`, e a mensagem de handoff as lista para o usuário.

## Restrições globais

- Repo: `/home/cesar/fccpd/single-lane-bridge/single-lane-bridge-teavm`, com seu próprio repositório git, branch `main`. Nunca fazer push. Ambiente: `. ~/.local/opt/env.sh` (JDK 17, Maven 3.9.9).
- Toda mensagem de commit termina com `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Nada de `se.chalmers`, nada de imagens de sprite, nenhum código ou coordenada de `../single-lane-bridge`.
- Pacote `bridge`. Classe do aluno `bridge.DefaultTrafficController`. Interface `bridge.TrafficController`, cujos quatro métodos declaram `throws InterruptedException`: `enterLeft`, `leaveRight` (carros indo para a direita) e `enterRight`, `leaveLeft` (carros indo para a esquerda).
- Tetos de desempenho: primeira visita ≤ 30 MB transferidos; cada rebuild depois do primeiro ≤ 10 s. Passar de qualquer um significa parar e reportar ao usuário.
- Navegadores: as versões atuais de Chrome, Edge e Firefox precisam funcionar; Safari é best-effort. As verificações automáticas usam Chromium headless via Playwright (instalação no nível do usuário em `~/.local/opt/pw-venv`).
- Debounce do rebuild: 1500 ms após a última edição.
- Chave de storage `single-lane-bridge.source`. Se o storage estiver bloqueado, mostrar o template e o status `Your browser is blocking storage — your work will not be saved`, e nunca gravar.
- Textos de status (exatos):
  - `Preparing compiler…`
  - `Building…`
  - `✔ Built HH:MM:SS — simulation restarted`
  - `✘ Not built — previous version still running`
  - `✘ Not built — no controller running yet`
  - `Collision: cars from both sides on the bridge`
  - `Simulation not responding — busy loop or deadlock?`
- Painel de saída: no máximo uma atualização do DOM por animation frame, limitado a 100 000 caracteres (o texto mais antigo é descartado).
- Rodapé: `Car icon: Font Awesome Free (CC BY 4.0) · Built with TeaVM`.
- Classes permitidas (nomes internos), e nada além delas:
  - `java/lang/`: `Object String StringBuilder CharSequence Comparable Number Integer Long Short Byte Character Boolean Float Double Math System Thread Runnable Throwable Exception RuntimeException Error InterruptedException IllegalStateException IllegalArgumentException IllegalMonitorStateException ArithmeticException IndexOutOfBoundsException ArrayIndexOutOfBoundsException NullPointerException NumberFormatException CloneNotSupportedException Override`
  - `java/io/PrintStream`, `java/io/Serializable`, `bridge/TrafficController`
  - Só para bootstrap (nenhuma referência a campo ou método permitida): `java/lang/invoke/StringConcatFactory`, `java/lang/invoke/MethodHandles$Lookup`, `java/lang/invoke/MethodType`, `java/lang/invoke/CallSite`
- Regras por membro:
  - `java/lang/Thread`: apenas `currentThread`, `sleep`, `getName`, `wait`, `notify`, `notifyAll`, `equals`, `hashCode`, `toString`.
  - `java/lang/System`: apenas `out`, `err`, `currentTimeMillis`, `nanoTime`, `identityHashCode`, `arraycopy`, `lineSeparator`.
- Regras por classe: `bridge/DefaultTrafficController` e `bridge/DefaultTrafficController$*` são sempre permitidas. Qualquer outra classe na saída do javac é rejeitada com `Only nested classes are allowed: <dotted name>`.
- Formato da mensagem de violação: `Not allowed: <dotted class>` ou `Not allowed: <dotted class>.<member>`.

## Foco da revisão

1. **Busy loop ou construtor que nunca retorna no código do aluno.** Esperado: o editor continua respondendo, o status mostra o texto de "not responding" em cerca de 3 s, e a próxima edição refaz o build e substitui o worker. → Tarefa 4 `test_busy_loop_does_not_freeze_editor`.
2. **Edições rápidas enquanto um build está em andamento.** Esperado: só o resultado do código mais recente é aplicado, e builds antigos na fila são pulados. → Tarefa 4 `test_only_latest_edit_is_applied`.
3. **Enxurrada de `println`** (`while (true) System.out.println(...)` dentro de uma chamada de carro). Esperado: a página continua respondendo e o painel de saída fica ≤ 100 000 caracteres. → Tarefa 4 `test_println_flood_is_capped`.
4. **Storage bloqueado.** Esperado: o template é mostrado, o status de aviso aparece, nenhuma exceção, e o build continua funcionando. → Tarefa 4 `test_storage_blocked`.
5. **Texto não ASCII** no código e no `println` (`"ponte ocupada — ação"`). Esperado: compila e é impresso corretamente no painel. → verificação do spike na Tarefa 2, depois Tarefa 4 `test_non_ascii_output`.

---

## Estrutura de arquivos

```
pom.xml                               parent: Java 17, JUnit, modules sim + checker
sim/pom.xml                           jar excludes bridge/DefaultTrafficController*.class
sim/src/main/java/bridge/TrafficController.java
sim/src/main/java/bridge/DefaultTrafficController.java     no-op stub, NOT in sim.jar
sim/src/main/java/bridge/sim/Direction.java                RIGHT (red, from left) / LEFT (blue, from right)
sim/src/main/java/bridge/sim/Road.java                     geometry constants + y(x, dir)
sim/src/main/java/bridge/sim/Car.java                      movement + controller calls (Runnable)
sim/src/main/java/bridge/sim/World.java                    cars, spawning, snapshot/collision
sim/src/main/java/bridge/sim/Frame.java                    encodes a snapshot as a string
sim/src/main/java/bridge/sim/Web.java                      JSO: postFrame, pollCommand (only JSO class)
sim/src/main/java/bridge/sim/Main.java                     wires World + threads (runs in browser)
sim/src/test/java/bridge/sim/{CarTest,WorldTest,FrameTest}.java
checker/pom.xml                       TeaVM maven plugin → target/checker/checker.js
checker/src/main/java/bridge/checker/Checker.java          pure Java, JVM-testable
checker/src/main/java/bridge/checker/web/CheckerExport.java  TeaVM entry exposing check()
checker/src/test/java/bridge/checker/{CheckerTest,Javac}.java
web/index.html, web/app.js, web/style.css
web/builder-worker.js, web/sim-worker.js
web/DefaultTrafficController.java    the template (single source of truth, fetched by app.js)
vendor/teavm-javac/{compiler.wasm,compiler.wasm-runtime.js,compile-classlib-teavm.bin,runtime-classlib-teavm.bin,LICENSE,SHA256SUMS,SOURCE.md}
vendor/fontawesome/{fa-solid-900.woff2,LICENSE.txt}
scripts/fetch-vendor.sh               (re)downloads vendor files, verifies SHA256SUMS
scripts/build-site.sh                 mvn package → assemble _site/
scripts/serve.sh                      python3 -m http.server -d _site 8000 (ensure .wasm → application/wasm)
tests/e2e/conftest.py, tests/e2e/test_*.py   Playwright (pytest) against a served _site
.github/workflows/pages.yml, README.md, .gitignore
```

---

### Tarefa 1: Repo, modelo da simulação (Java puro)

**Arquivos:** o `pom.xml` raiz, `.gitignore` (`target/ _site/ .superpowers/ __pycache__/`), `sim/pom.xml`, `TrafficController`, o stub `DefaultTrafficController`, `Direction`, `Road`, `Car`, `World`, `Frame` e seus testes.

**Interfaces (produzidas):**
- `enum Direction { RIGHT, LEFT }`. RIGHT significa que o carro surge na borda esquerda, é desenhado em vermelho e chama `enterLeft`/`leaveRight`. LEFT significa que surge na borda direita, é desenhado em azul e chama `enterRight`/`leaveLeft`.
- `final class Road`: `WIDTH = 960`, `HEIGHT = 320`, `BRIDGE_START = 400`, `BRIDGE_END = 560`, `CAR_LENGTH = 44`, `GAP = 14`, `STEP = 3` (px por tick), `TICK_MS = 30`, `LANE_Y_RIGHT = 196`, `LANE_Y_LEFT = 124`, `BRIDGE_Y = 160`, `RAMP = 70`.
  - `static int y(double x, Direction d)`: o y da faixa, interpolado linearmente até `BRIDGE_Y` ao longo dos `RAMP` px antes e depois do vão da ponte.
- `class Car implements Runnable`: `Car(int id, Direction d, double x, TrafficController c, World w)`.
  - `x` é a borda esquerda do carro.
  - `boolean step() throws InterruptedException` avança um tick. Retorna `false` quando o carro já saiu totalmente do canvas.
  - `run()` repete `step()` + `Thread.sleep(TICK_MS)`, remove o carro do mundo ao final e sai silenciosamente em caso de `InterruptedException`. Em qualquer outra `RuntimeException` vinda do controlador, imprime `Car stopped: controller threw <e>` em `System.err`, remove o carro e sai.
  - Getters: `id()`, `direction()`, `x()`, `onBridge()` (entrou e ainda não saiu).
  - Movimento a cada passo:
    1. Se o carro à frente no mesmo sentido estiver mais perto que `GAP`, não se mover.
    2. Caso contrário, mover `STEP`.
    3. RIGHT chama `enterLeft()` uma vez quando `x + CAR_LENGTH >= BRIDGE_START`, e `leaveRight()` uma vez quando `x >= BRIDGE_END`.
    4. LEFT é espelhado: `enterRight()` uma vez quando `x <= BRIDGE_END`, e `leaveLeft()` uma vez quando `x + CAR_LENGTH <= BRIDGE_START`.
- `class World`: `World(TrafficController c)`.
  - `Car spawn(Direction d)` cria o carro e o adiciona, mas não inicia uma thread. RIGHT surge em `x = min(-CAR_LENGTH, lastRight.x - CAR_LENGTH - GAP)`. LEFT surge em `x = max(WIDTH, lastLeft.x + CAR_LENGTH + GAP)`.
  - `Car ahead(Car c)` retorna o carro mais próximo à frente, no mesmo sentido.
  - `void remove(Car c)`.
  - `List<CarState> snapshot()`.
  - `record CarState(int id, Direction d, int x, int y, boolean crashed)`. `crashed` é verdadeiro para todo carro na ponte quando há carros dos dois sentidos na ponte.
  - Todos os métodos são thread-safe (synchronized no mundo).
- `final class Frame`: `static String encode(List<CarState> cars)` produz `id,R|L,x,y,0|1` unidos por `;` (string vazia quando não há carros).

- [ ] **Passo 1:** `git init -b main`, configurar a identidade local do repo (`cesar` / o mesmo e-mail do outro repo), adicionar o `.gitignore` e commitar o `docs/` existente como `docs: TeaVM bridge design and plan`.
- [ ] **Passo 2: Escrever os testes que falham.** Os testes chamam `step()` diretamente (sem threads) com um controlador gravador que acrescenta os nomes dos métodos a uma lista:
  - `CarTest.rightCarEntersOnceWhenFrontReachesBridge`: colocar um carro RIGHT em `x = BRIDGE_START - CAR_LENGTH - 2` e dar um passo. Esperado `[enterLeft]`. Dar mais 5 passos e a lista não muda.
  - `CarTest.rightCarLeavesOnceWhenRearClears`: dar passos até `x >= BRIDGE_END`. Esperado: a lista termina com `leaveRight`, que aparece uma única vez.
  - `CarTest.leftCarMirrors`: um carro LEFT a partir de `x = BRIDGE_END + 2` acaba registrando `[enterRight, leaveLeft]`.
  - `CarTest.keepsGapBehindStoppedCar`: um carro da frente fica parado (nunca recebe passos), e o carro de trás, criado atrás dele, recebe 200 passos. Então `leader.x() - (follower.x() + CAR_LENGTH) >= GAP`, e a distância é `< GAP + STEP`.
  - `CarTest.runtimeExceptionStopsCarAndReports`: `enterLeft` lança `new IllegalStateException("boom")`. Capturar `System.err` e rodar `run()` numa thread, com join de até 5 s. A thread terminou, a saída contém `Car stopped: controller threw java.lang.IllegalStateException: boom`, e o mundo não tem carros.
  - `CarTest.stepReturnsFalseWhenOffCanvas`.
  - `WorldTest.secondSpawnQueuesBehindFirst`: dois spawns RIGHT dão `second.x() == first.x() - CAR_LENGTH - GAP`.
  - `WorldTest.snapshotFlagsCrashWhenBothDirectionsOnBridge`.
  - `WorldTest.noCrashWithOneDirection`.
  - `WorldTest.yBlendsOntoBridge`: `Road.y(BRIDGE_START, RIGHT) == BRIDGE_Y`, `Road.y(0, RIGHT) == LANE_Y_RIGHT` e `Road.y(0, LEFT) == LANE_Y_LEFT`.
  - `FrameTest.encodesCars`: dois estados dão exatamente `"1,R,10,196,0;2,L,600,124,1"`.
- [ ] **Passo 3:** Rodar `mvn -q test`. Esperado: FALHA de compilação.
- [ ] **Passo 4:** Implementar. Em `sim/pom.xml`, configurar `maven-jar-plugin` `<excludes><exclude>bridge/DefaultTrafficController*.class</exclude></excludes>` e `<finalName>sim</finalName>`.
- [ ] **Passo 5:** Rodar `mvn -q test`. Esperado: PASSA. `unzip -l sim/target/sim.jar | grep -c DefaultTrafficController` dá `0`.
- [ ] **Passo 6:** Commitar `feat: bridge simulation model`.

### Tarefa 2: Vendorizar o teavm-javac, `Main`/`Web` e o spike de GO/NO-GO

**Arquivos:**
- `vendor/teavm-javac/*`, `scripts/fetch-vendor.sh`, `scripts/build-site.sh`, `scripts/serve.sh`.
- `sim/.../Web.java`, `sim/.../Main.java`.
- `web/spike.html`, `web/spike.js` (o spike é apagado na Tarefa 4).
- `tests/e2e/conftest.py`, `tests/e2e/test_spike.py`.

**Interfaces:**
- Produz `Web`, feita só de métodos estáticos `@JSBody`:
  - `static void postFrame(String frame)` → `self.postMessage({type:"frame", data: frame})`.
  - `static String pollCommand()` → `(self.__commands && self.__commands.length) ? self.__commands.shift() : null`, retornando `"R"` ou `"L"`.
  - Adicionar `teavm-jso` 0.17.0 como dependência `provided`.
- Produz `Main.main(String[])`:
  - cria `new World(new DefaultTrafficController())`;
  - inicia uma thread de frames que chama `Web.postFrame(Frame.encode(world.snapshot()))` a cada 40 ms;
  - inicia uma thread de comandos que faz polling a cada 50 ms e, ao receber `"R"`/`"L"`, executa `new Thread(world.spawn(dir)).start()`.
- Produz `scripts/build-site.sh`, que monta `_site/` com:
  - `web/*` (excluindo `spike*` a partir da Tarefa 4);
  - `vendor/teavm-javac/*` → `_site/teavm/`;
  - `vendor/fontawesome/*` → `_site/fonts/`;
  - `sim/target/sim.jar` → `_site/sim.jar`;
  - `checker/target/checker/checker.js` → `_site/checker.js` (a partir da Tarefa 3).

- [ ] **Passo 1:** Escrever `scripts/fetch-vendor.sh`.
  - Ele baixa `compiler.wasm`, `compiler.wasm-runtime.js`, `compile-classlib-teavm.bin` e `runtime-classlib-teavm.bin` de `https://teavm.org/playground/`.
  - Ele baixa o `LICENSE` do teavm-javac de `https://raw.githubusercontent.com/konsoletyper/teavm-javac/master/LICENSE`.
  - Ele baixa `fa-solid-900.woff2` e `LICENSE.txt` da release 6.7.2 do Font Awesome Free no cdnjs (`https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.7.2/webfonts/fa-solid-900.woff2`; texto da licença de `https://raw.githubusercontent.com/FortAwesome/Font-Awesome/6.x/LICENSE.txt`).
  - Ele grava `SHA256SUMS` quando o arquivo não existe e, caso contrário, verifica contra ele.
  - Escrever `SOURCE.md`: as URLs de origem, a data do download e o commit do teavm-javac `2026-11-22 "Switch to stable TeaVM version"` (TeaVM 0.17.0). Rodar o script e commitar os arquivos.
- [ ] **Passo 2:** Implementar `Web` e `Main`. `mvn -q package` passa.
- [ ] **Passo 3: Instalar o Playwright.**
  - `python3 -m venv ~/.local/opt/pw-venv && ~/.local/opt/pw-venv/bin/pip install pytest playwright && ~/.local/opt/pw-venv/bin/playwright install chromium`.
  - Se `playwright install-deps` precisar de sudo e o Chromium não abrir, parar e informar ao usuário quais bibliotecas do sistema estão faltando.
  - Escrever `tests/e2e/conftest.py`: uma fixture de sessão que roda `scripts/build-site.sh` uma vez e serve `_site` numa porta livre com `http.server` (com `.wasm` mapeado para `application/wasm`), mais uma fixture `page` que coleta os erros do console.
- [ ] **Passo 4: Escrever o spike** (`web/spike.html` + `web/spike.js`). É um module worker montado inline a partir de `spike.js` e faz o seguinte:
  1. `load("teavm/compiler.wasm")` via `teavm/compiler.wasm-runtime.js`. `setSdk` e `setTeaVMClasslib` com os dois arquivos `.bin`. `addJarFile(sim.jar)`.
  2. `addSourceFile("bridge/DefaultTrafficController.java", SRC)`. SRC é uma solução correta com monitor usando `synchronized`/`while (...) wait()`/`notifyAll()` que imprime `"ação " + count` em `enterLeft`.
  3. Chamar `compile()`, depois registrar `listOutputFiles()` no log e rodar `generateWebAssembly({outputName:"app", mainClass:"bridge.sim.Main"})`.
  4. Iniciar um segundo worker. Ele carrega o wasm pelo mesmo `load` do runtime, com `installImports` que acumulam o `putcharStdout` em linhas, define `self.__commands = ["R","R","L"]` e chama `exports.main([])`.
  5. Reportar para a página como `window.SPIKE = {compileMs, generateMs, secondBuildMs, outputFiles, frames, stdout}`. `secondBuildMs` é um rebuild completo com o código alterado, cronometrado separadamente.
- [ ] **Passo 5: Escrever `test_spike.py`.** Abrir `/spike.html` e esperar até 120 s por `window.SPIKE`. Verificar tudo o que segue:
  - `outputFiles` contém exatamente `bridge/DefaultTrafficController.class`;
  - pelo menos 10 frames foram recebidos, e algum frame contém tanto `,R,` quanto `,L,`;
  - `stdout` contém `ação 1`;
  - `secondBuildMs < 10000`;
  - o total de bytes baixados (soma dos tamanhos das respostas via `page.on("response")`) fica abaixo de 30 MB.

  Imprimir todos os tempos.
- [ ] **Passo 6:** Rodar `~/.local/opt/pw-venv/bin/pytest tests/e2e/test_spike.py -s`. Esperado: PASSA, com os tempos impressos.
  - **Se os passos do javac/TeaVM falharem, as threads se comportarem mal ou um teto for ultrapassado: PARAR.** Reportar ao usuário a falha exata e os números, e não continuar.
  - Se `ação` sair corrompido só porque o `putchar` entrega bytes UTF-8, decodificar com `TextDecoder` no buffer de linhas e rodar de novo. Isso conta como correção, não como falha.
- [ ] **Passo 7: Pedir ao usuário** que abra `http://localhost:8000/spike.html` (`scripts/serve.sh`) no próprio navegador e confirme que o resultado impresso mostra os frames e `ação 1`.
- [ ] **Passo 8:** Commitar `feat: vendored in-browser compiler and spike`. Registrar os tempos no ledger.

### Tarefa 3: Checker de bytecode (testado na JVM) + `checker.js`

**Arquivos:** `checker/pom.xml`, `Checker.java`, `web/CheckerExport.java`, `CheckerTest.java`, `Javac.java` (helper de teste).

**Interfaces (produzidas):**
- `public static List<String> Checker.check(String classFileName, byte[] bytes)`. `classFileName` tem a forma `bridge/DefaultTrafficController$1.class`. O resultado é uma lista ordenada e sem duplicatas de mensagens, exatamente nos formatos das Restrições globais; vazia significa OK. A varredura cobre:
  - todo `CONSTANT_Class` (sem os invólucros de array);
  - todo `L…;` em descritores de campo/método, descritores `NameAndType`, `MethodType` e atributos `Signature`;
  - todo dono+nome de `Fieldref`/`Methodref`/`InterfaceMethodref`, contra as regras por membro.
  - A regra de nome de classe (`Only nested classes…`) usa `this_class`.
- `checker.js`: um build **JavaScript** do `CheckerExport` feito pelo TeaVM. Usar o goal `compile` do `teavm-maven-plugin` 0.17.0, com `targetType` `JAVASCRIPT`, saída em módulo ES2015 e `targetDirectory` `target/checker`. Ele precisa poder ser importado num module worker como `import { check } from "./checker.js"`, onde `check(name: string, bytes: Int8Array): string[]`. Se o plugin não conseguir exportar uma função nomeada, fazer `CheckerExport.main` atribuir `globalThis.bridgeCheck` via um `@JSFunctor` e importar o módulo pelo efeito colateral. Registrar no ledger a opção usada.

- [ ] **Passo 1: Escrever os testes que falham.** `Javac.compile(String source)` usa o compilador `ToolProvider` do JDK com `--release 17`, o classpath `sim/target/classes` e uma saída em memória ou temporária, e retorna `Map<String,byte[]>` com chaves `bridge/…class`. `CheckerTest` é parametrizado.
  - **PERMITIDOS** (cada um é um membro inserido no template; `checkAll` retorna vazio):
    - o template;
    - uma solução completa com monitor usando concatenação de strings `"n=" + n` (indy);
    - `var x = 1;` num método;
    - uma switch expression sobre um `int`;
    - um text block;
    - `Thread.sleep(5)`, `Thread.currentThread().getName()`;
    - `System.out.println`, `System.err.println`, `System.currentTimeMillis()`;
    - um `Runnable` anônimo;
    - `synchronized (DefaultTrafficController.class) { }`;
    - `Integer.parseInt("3")`;
    - `int[] b = a.clone()`.
  - **REJEITADOS** (`membro no código | mensagem esperada`):
    - `java.util.concurrent.Semaphore s;` | `Not allowed: java.util.concurrent.Semaphore`
    - `void q(){ System.exit(0); }` | `Not allowed: java.lang.System.exit`
    - `void q(){ Thread.currentThread().stop(); }` | `Not allowed: java.lang.Thread.stop`
    - `void q(){ new Thread().start(); }` | `Not allowed: java.lang.Thread.<init>`
    - `Runnable r = () -> {};` | `Not allowed: java.lang.invoke.LambdaMetafactory`
    - `record P(int a) {}` | `Not allowed: java.lang.Record`
    - `enum E { A }` | `Not allowed: java.lang.Enum`
    - `Object c = getClass();` | `Not allowed: java.lang.Class`
    - `void q(){ java.lang.invoke.MethodType.methodType(void.class); }` | `Not allowed: java.lang.invoke.MethodType.methodType`
    - uma segunda classe de nível superior `class Helper {}` no arquivo | `Only nested classes are allowed: bridge.Helper`
- [ ] **Passo 2:** Rodar `mvn -q test -pl checker -am`. Esperado: FALHA (não existe `Checker`).
- [ ] **Passo 3:** Implementar `Checker`, depois `CheckerExport` e a configuração do plugin do TeaVM.
- [ ] **Passo 4:** Rodar `mvn -q package`. Esperado: os testes PASSAM e `checker/target/checker/checker.js` existe.
- [ ] **Passo 5:** Commitar `feat: bytecode allowlist checker`.

### Tarefa 4: A página e os workers

**Arquivos:** `web/index.html`, `web/app.js`, `web/style.css`, `web/builder-worker.js`, `web/sim-worker.js`, `web/DefaultTrafficController.java`. Apagar `web/spike*`. Adicionar `tests/e2e/test_page.py`.

**Interfaces:**
- Mensagens do builder worker.
  - Entrada: `{type:"build", generation, source}`.
  - Saída: `{type:"ready"}` quando o ambiente termina de carregar, depois `{type:"result", generation, ok, messages, wasm?}`.
    - `messages` é uma string. Os diagnósticos de compilação têm o formato `Line N: message` (um por linha, só erros).
    - As violações do checker vêm uma por linha.
    - As falhas do TeaVM vêm como suas mensagens de diagnóstico.
    - Exceções inesperadas vêm como `Internal error: <message>`.
  - Ele guarda apenas a requisição pendente mais nova: quando chega um novo `build` enquanto outro está rodando, qualquer requisição mais antiga na fila é substituída. Um resultado cuja geração é mais antiga que a requisição mais nova recebida ainda é enviado, e a página o ignora.
- Mensagens do worker de simulação.
  - Entrada: `{type:"start", wasm}` e `{type:"add", dir:"R"|"L"}`.
  - Saída: `{type:"frame", data}`, `{type:"output", text}` (em lotes a cada 100 ms) e `{type:"crashed", message}` quando `main` lança exceção.
- Comportamento do `app.js`:
  - **Inicialização:**
    1. Buscar o template.
    2. Ler o storage (tratando o storage bloqueado conforme as Restrições globais).
    3. Criar o CodeMirror 6 (`https://esm.sh/codemirror@6.0.1` + `https://esm.sh/@codemirror/lang-java@6.0.1`) com o texto.
    4. Desenhar a estrada vazia.
    5. Iniciar o builder com o status `Preparing compiler…` e fazer o build assim que ele reportar `ready`.
  - **Edições:** debounce de 1500 ms, depois salvar, definir `Building…`, incrementar a geração e enviar o build.
  - **Ao receber um resultado da geração mais recente:**
    - ok → encerrar o worker de simulação antigo, iniciar um novo, limpar a saída, definir `✔ Built …`;
    - caso contrário → mostrar as mensagens e o status `✘ Not built — …`.
  - **Watchdog:** se a simulação em execução não enviar nenhum frame por 3000 ms, definir `Simulation not responding — busy loop or deadlock?`.
  - **Desenho:** a cada animation frame, desenhar a estrada (grama, faixas de aproximação em asfalto, rampas, tabuleiro da ponte com guarda-corpos, marcações tracejadas) e cada carro como `` em `900 36px "Font Awesome 6 Free"`. Os carros RIGHT vermelhos `#d33` são espelhados com `scale(-1,1)`; os carros LEFT azuis `#36c` não são espelhados. Um carro em colisão ganha um brilho laranja, e o status mostra o texto de colisão enquanto houver algum carro em colisão.
  - **Botões:** Add Left / Add Right enviam `add` R / L. Reset usa `confirm("Replace your code with the original template? This cannot be undone.")`.
  - Rodapé conforme as Restrições globais.
- Versionamento de cache (seção "Cache" da spec):
  - `scripts/build-site.sh` grava `_site/version.js` (`export const VERSION = "<git short sha>"`).
  - `index.html` carrega `app.js?v=…`. O script de build substitui o token `__VERSION__` em `index.html`.
  - `app.js` e os workers importam `version.js` e acrescentam `?v=${VERSION}` a toda URL de fetch, import ou worker: `sim.jar`, `checker.js`, `teavm/*`, `*-worker.js` e o template.
  - Teste `test_resources_are_versioned`: toda requisição desses arquivos leva `?v=`.

- [ ] **Passo 1: Escrever os testes que falham** em `test_page.py`. Cada teste abre `/` e, quando indicado, define o texto do editor com `page.evaluate` através de um hook de teste `window.__editor` (`setText`, `getText`) que o `app.js` expõe:
  - `test_template_builds`: o status bate com `✔ Built` em até 60 s, e clicar em Add Left e depois em Add Right gera um frame com carros em até 5 s (hook `window.__lastFrame`).
  - `test_compile_error_keeps_previous`: inserir `int x` sem `;`. O status vira `✘ Not built — previous version still running`, e a saída contém `Line `.
  - `test_forbidden_is_rejected`: inserir `java.util.concurrent.Semaphore s;`. A saída contém `Not allowed: java.util.concurrent.Semaphore`.
  - `test_reload_restores_code`: definir o texto, esperar 2 s, recarregar, e o texto do editor é igual.
  - `test_busy_loop_does_not_freeze_editor`: um construtor com `while (true) {}`, depois de um build bem-sucedido. Em até 6 s o status mostra o texto de "not responding", e `__editor.setText` continua funcionando (`evaluate` retorna em até 1 s).
  - `test_only_latest_edit_is_applied`: três códigos válidos diferentes, com 300 ms de intervalo; o status final é `✔ Built`, e o marcador de stdout impresso no construtor é igual ao do terceiro código.
  - `test_println_flood_is_capped`: `enterLeft` imprime num laço `while(true)`, depois Add Left. Após 5 s, o tamanho da saída é ≤ 100000, e `page.evaluate("1+1")` retorna em até 1 s.
  - `test_storage_blocked`: `add_init_script` faz o getter de `localStorage` lançar exceção. O template é mostrado, o status de aviso aparece, e o build continua funcionando.
  - `test_non_ascii_output`: imprimir `"ponte ocupada — ação"` mostra exatamente isso na saída.
  - `test_no_console_errors`: nenhum erro de página durante `test_template_builds`.
- [ ] **Passo 2:** Rodar `pytest tests/e2e/test_page.py`. Esperado: FALHA.
- [ ] **Passo 3:** Implementar. Escrever o template exatamente assim:

```java
package bridge;

/*
 * Single-lane bridge.
 *
 * Red cars drive to the right: they call enterLeft() when they reach the
 * bridge and leaveRight() when they have crossed it.
 * Blue cars drive to the left: enterRight() ... leaveLeft().
 * Never let cars from both sides be on the bridge at the same time.
 *
 * Allowed: primitive types, arrays, String, fields, synchronized,
 * wait(), notify() and notifyAll(). Nothing from java.util.concurrent,
 * no other libraries, no lambdas, no new threads.
 * Don't busy-wait: block with wait() inside a while loop.
 * System.out.println output appears in the panel below.
 */
public class DefaultTrafficController implements TrafficController {

    public void enterLeft() throws InterruptedException {
    }

    public void leaveRight() throws InterruptedException {
    }

    public void enterRight() throws InterruptedException {
    }

    public void leaveLeft() throws InterruptedException {
    }
}
```

- [ ] **Passo 4:** Rodar a suíte inteira: `mvn -q test` mais `pytest tests/e2e`. Esperado: tudo PASSA.
- [ ] **Passo 5: Pedir ao usuário** que teste `http://localhost:8000/` no navegador: escrever uma solução de verdade, adicionar carros dos dois lados, quebrá-la e recarregar a página.
- [ ] **Passo 6:** Commitar `feat: editor page, builder and simulation workers`.

### Tarefa 5: Deploy

**Arquivos:** `.github/workflows/pages.yml`, `README.md`, `tests/e2e/test_base_path.py`.

- [ ] **Passo 1:** `test_base_path.py` serve o `_site` copiado em `/<tmp>/root/single-lane-bridge/` e abre `/single-lane-bridge/`. Status `✔ Built` em até 60 s. Rodar. Esperado: PASSA (todas as URLs são relativas).
- [ ] **Passo 2: Workflow.**
  - Gatilhos: push na `main` e `workflow_dispatch`.
  - Permissões: `contents: read`, `pages: write`, `id-token: write`.
  - Job `build`: checkout@v4, setup-java@v4 (temurin 17, cache do maven), `bash scripts/build-site.sh`, upload-pages-artifact@v3 com `_site`.
  - Job `deploy`: deploy-pages@v4.
  - Os arquivos de vendor são commitados, então o CI não baixa nada.
- [ ] **Passo 3: README.** Cobrir o que é o projeto, a execução local (`scripts/build-site.sh && scripts/serve.sh`), os testes e o deploy (push e depois definir o Source do Pages como GitHub Actions). Adicionar licenças/créditos do TeaVM e do teavm-javac (Apache-2.0), do CodeMirror (MIT) e do Font Awesome Free (ícones CC BY 4.0, fonte OFL).
- [ ] **Passo 4:** Commitar `ci: deploy to GitHub Pages`. Explicar ao usuário como criar o repo e fazer push. Não fazer push.
