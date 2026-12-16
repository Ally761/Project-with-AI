# GameAgent

A small AI assistant that helps you figure out what to play. Tell it what you like (or don't), and it recommends games,
shows gaming news picked for you, plans when to play them and guesses how long they'll take you.
It runs as a window (GUI) or in the terminal (CLI) - same features either way.

Demo video: https://drive.google.com/file/d/1TDejDM4c5ST1gJxHoUVsKU3dj7qx6lFT/view?usp=sharing

## What you need

- **Java 17 or newer** (check with `java -version`). That's the only requirement, there is nothing else to install:
  the project has no outside libraries.
- **An API key for an AI model.** The default is Google Gemini, which has a free tier:
  get a key at <https://aistudio.google.com/apikey>.

## Setting it up

1. Copy `.env.example` to a new file called `.env`.
2. Open `.env` and replace `YOUR_LOCAL_API_KEY_HERE` with your key (`LLM_API_KEY=...`).

`.env` is in `.gitignore`, so your key stays on your computer. Never commit it or paste it anywhere public.

## Running it

| | Windows | macOS / Linux |
|---|---|---|
| Window (GUI) | `run-gui.bat` | `./run-gui.sh` |
| Terminal (CLI) | `run.bat` | `./run.sh` |

These compile the code and start the app. Run them from the project folder so it can find your `.env`.
If you use Maven instead: `mvn package`, then `java -jar target/game-agent.jar` (CLI)
or `java -cp target/game-agent.jar gameagent.gui.GuiMain` (GUI).

Your profile and saved data go in a `data/` folder, which is also git-ignored.
No key? The app still starts, but anything that needs the AI will tell you so.

## KUMA evaluation session

These steps assume JDK 17+, Maven, Docker, and the sibling `Stage3-Instruction`
course folder are available.

The evaluation entry point lives in this project. It keeps one `AgentController`
and conversation alive for one process, reads one UTF-8 JSON request per line,
and writes one JSON response per line until EOF. Diagnostics go to stderr. The
dependency-free build does not export OTLP traces, so responses report
`telemetry_export_ok: false`; KUMA can still evaluate the actual answer.

### Build the JAR and image

```sh
mvn -Pkuma-eval package
```

This creates `target/my-agent.jar`. To run the protocol directly, use
`java -jar target/my-agent.jar --eval-session` and send JSON lines containing
`id` and `input` on stdin.

Before the official run, update the course demo's `requirement.md` to describe
GameAgent's actual features, limits, and starting state; it currently describes
the calculator sample. Then, from the project directory in PowerShell:

```powershell
mvn -Pkuma-eval package
$courseDemo = (Resolve-Path '..\Stage3-Instruction\KUMA-Java\course-demo').Path
Copy-Item -LiteralPath 'target\my-agent.jar' -Destination (Join-Path $courseDemo 'my-agent.jar') -Force
Push-Location $courseDemo
docker build -t java-agent-eval:course .
Pop-Location
```

### Run local preflight

Enter the model key in the terminal. `Read-Host -AsSecureString` hides it as you
type; the key is passed to Docker as an environment variable, not read from a
file. These example questions make the second turn depend on the first:

```powershell
Set-Location $courseDemo
$env:LLM_MODEL = 'gemini-3.5-flash-lite'
$env:LLM_THINKING_LEVEL = 'minimal'
$secureModelKey = Read-Host 'Model API key' -AsSecureString
$env:LLM_API_KEY = [System.Net.NetworkCredential]::new('', $secureModelKey).Password
$env:PREFLIGHT_INPUTS = '["I love Hades and Dead Cells for their fast combat, but I dislike grinding.","Based on the games and preferences I just told you, recommend three games and explain why they fit."]'
Remove-Item Env:PREFLIGHT_MOCK_MODEL -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Path 'results' -Force | Out-Null
docker run --rm -e LLM_API_KEY -e LLM_MODEL -e LLM_THINKING_LEVEL -e PREFLIGHT_INPUTS --mount "type=bind,source=$((Resolve-Path '.\results').Path),target=/results" java-agent-eval:course python preflight.py
Remove-Item Env:LLM_API_KEY
Remove-Item Env:LLM_MODEL
Remove-Item Env:LLM_THINKING_LEVEL
Remove-Item Env:PREFLIGHT_INPUTS
Remove-Variable secureModelKey
```

The app defaults to Gemini, so `LLM_API_KEY` is the expected key variable. If
using an OpenAI-compatible provider, also pass the needed `LLM_PROVIDER`,
`LLM_MODEL`, and `LLM_BASE_URL` variables to `docker run`. Do not set
`PREFLIGHT_MOCK_MODEL=1`; the bundled mock supports only the calculator example.

### Run official KUMA evaluation

This contacts KUMA to generate a Case and submit it for judging. Enter both keys
in the terminal when prompted; neither is stored in the image or JAR. Official
Case generation and judging use KUMA credit:

```powershell
Set-Location $courseDemo
$env:LLM_MODEL = 'gemini-3.5-flash-lite'
$env:LLM_THINKING_LEVEL = 'minimal'
$secureModelKey = Read-Host 'Model API key' -AsSecureString
$env:LLM_API_KEY = [System.Net.NetworkCredential]::new('', $secureModelKey).Password
$secureKumaKey = Read-Host 'KUMA API key' -AsSecureString
$env:KUMA_API_KEY = [System.Net.NetworkCredential]::new('', $secureKumaKey).Password
$env:KUMA_MAX_STEPS = '3'
New-Item -ItemType Directory -Path 'results' -Force | Out-Null
docker run --rm -e KUMA_API_KEY -e LLM_API_KEY -e LLM_MODEL -e LLM_THINKING_LEVEL -e KUMA_MAX_STEPS --mount "type=bind,source=$((Resolve-Path '.\results').Path),target=/results" java-agent-eval:course
Remove-Item Env:KUMA_API_KEY
Remove-Item Env:LLM_API_KEY
Remove-Item Env:LLM_MODEL
Remove-Item Env:LLM_THINKING_LEVEL
Remove-Item Env:KUMA_MAX_STEPS
Remove-Variable secureModelKey, secureKumaKey
```

Reports and saved run evidence appear in `course-demo/results/`. A Judge report
can pass, report issues, or say evidence was insufficient; completion of the run
does not by itself mean the agent passed.

## What it can do

| Feature | In the window | In the terminal |
|---|---|---|
| Game recommendations + saved catalogue | Recommend tab | `/recommend`, `/catalog` |
| Your profile (likes, dislikes, notes) | Profile tab | `/profile`, `/like`, `/dislike`, `/note` |
| Rate games you've played | Feedback tab | `/rate` |
| Short interview to fill in your tastes | Feedback tab | `/refine` |
| Steam profile link | Steam tab | `/steam <profile link>` |
| Curveball roulette (one popular, one hidden gem) | Recommend tab | `/curveball` |
| Gaming news | News tab | `/news` |
| Gaming calendar | Calendar tab | `/calendar` |
| Friend recommendations | Friends tab | `/friends` |
| Playtime estimator | Playtime tab | `/playtime <game>` |
| Chat with the agent | Chat tab | just type |

Type `/help` in the terminal for every command.

## Example

```
you> I loved Hades and Dead Cells but I hate grinding. I only have about 45 minutes a night.
agent> Got it! Here are some picks that fit short, punchy sessions.
1. Hollow Knight  (match 88%) ...
you> /rate Hades | 5 | great combat, weak story
you> /curveball
you> /steam https://steamcommunity.com/id/yourname
you> /calendar when mon,wed 20:00-22:00; sat 14:00-18:00
you> /calendar make month mix
you> /playtime Hades
```

## Good to know

- **Steam:** the app reads your public profile page (no login or Steam key). Steam only shows a profile's most-played
  games that way, so that's all it can learn from you or your friends. Set your profile and game details to Public.
- **Playtime:** typical times come from IGDB if you add `IGDB_CLIENT_ID` and `IGDB_CLIENT_SECRET` to `.env`
  (free at <https://dev.twitch.tv/console>). Without them, the AI makes an estimate and says so.
- **Other AI models:** set `LLM_PROVIDER=openai` (plus model, key and `LLM_BASE_URL`) to use any OpenAI-compatible service.

## Tests

Run `test.bat` (Windows) or `./test.sh` (macOS / Linux). They work offline with fake servers and a fake AI,
so they don't use your key. They also include checks that keep the design patterns intact.

The separate JUnit 5 suite runs with `mvn test`. Its tests are in `src/maven-test/java`,
so the plain `javac` scripts continue compiling only `src/test/java` without JUnit on
their classpath. The JUnit tests use fakes and temporary directories and make no live API calls.

## How it's built

Both the GUI and CLI only talk to one class, `AgentController`, which passes work to the services.
Design patterns used: Facade, Strategy, Factory Method, Observer, Adapter, Decorator, Command and Null Object.
The full feature-to-class mapping is in the Stage 2 report.

## AI tools and models

- Built with Claude (Anthropic) as a coding assistant.
- The app itself uses Google Gemini by default (`gemini-3.7-flash`, with fallback models).
- The Stage 3 KUMA integration was assisted with Codex.
