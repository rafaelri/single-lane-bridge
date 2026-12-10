# Single-Lane Bridge

Um exercício de monitores Java no navegador. Os alunos escrevem uma única classe,
`bridge.DefaultTrafficController`, usando apenas Java básico mais `synchronized`, `wait()` e
`notify()`/`notifyAll()`, e a veem controlar carros vermelhos e azuis que dividem uma ponte de
uma só faixa.

Tudo roda no navegador, sem servidor:

- O editor (CodeMirror 6) salva o código do aluno no `localStorage` e refaz o build cerca de
  1,5 s depois que a digitação para.
- Um **builder worker** compila o código com javac e TeaVM rodando no navegador
  ([teavm-javac](https://github.com/konsoletyper/teavm-javac)). Ele confere cada classe compilada
  contra uma allowlist (`checker/`) e depois faz o TeaVM transformar a simulação mais a classe do
  aluno em um programa WebAssembly.
- Um **worker de simulação** executa esse programa. Cada carro é uma thread Java que chama o
  controlador. A página desenha num canvas os frames que ele envia.
- Código proibido é rejeitado com uma mensagem que o identifica, por exemplo
  `Not allowed: java.lang.System.exit`. Isso inclui `java.util.concurrent`, coleções,
  reflection, lambdas, criação de threads e a maior parte de `Thread` e `System`.
- Um programa do aluno em deadlock ou em busy loop trava apenas o próprio worker. O editor
  continua respondendo, e o próximo build substitui o worker.

## Estrutura

| Caminho | O que é |
|---|---|
| `sim/` | Simulação (estrada, carros, mundo) e a interface `TrafficController`. Empacotada como `sim.jar` para o compilador no navegador. |
| `checker/` | Checker de bytecode por allowlist, testado na JVM e compilado pelo TeaVM em `checker.js`. |
| `web/` | A página, os dois workers e o template do aluno `DefaultTrafficController.java`. |
| `vendor/teavm-javac/` | O compilador no navegador, compilado a partir do código-fonte (veja o `SOURCE.md` dele). |
| `vendor/fontawesome/` | Fonte solid do Font Awesome Free, que fornece o ícone do carro. |
| `tests/e2e/` | Testes no navegador (Playwright, Chromium headless). |

## Build e execução local

Requer JDK 17 e Maven.

```bash
scripts/build-site.sh     # mvn package + assemble _site/
scripts/serve.sh          # http://localhost:8000/
```

## Testes

```bash
mvn test                                   # simulation + checker (JVM)
pip install pytest playwright && playwright install chromium
pytest tests/e2e                           # builds the site, then drives it in headless Chromium
```

## Deploy (GitHub Pages)

1. Crie um repositório no GitHub e faça push da `main`.
2. Em **Settings → Pages**, defina **Source** como **GitHub Actions**.

O workflow `.github/workflows/pages.yml` faz o build e publica `_site/`. Todas as URLs são
relativas, então o site funciona em `https://<user>.github.io/<repo>/`.

## Atualizando o compilador no navegador

`scripts/build-teavm-javac.sh` recompila `vendor/teavm-javac/` a partir de um commit fixo do
teavm-javac. Requer JDK 22+ (o 25 funciona). Os arquivos pré-compilados do teavm.org são mais
antigos e não conseguem resolver `wait()`/`notify()`.

## Créditos e licenças

- TeaVM e teavm-javac, de Alexey Andreev: Apache-2.0.
- OpenJDK javac (dentro de `compiler.wasm`): GPLv2 com a Classpath Exception; revisão do jdk25u e
  links para o código-fonte em `vendor/teavm-javac/SOURCE.md`, textos de licença em
  `vendor/teavm-javac/openjdk/`.
- CodeMirror: MIT, carregado do esm.sh.
- Ícone do carro: Font Awesome Free 6. Ícones CC BY 4.0, fonte SIL OFL 1.1.

O site publicado inclui esses textos de licença em `licenses/`, com link no rodapé da página.
