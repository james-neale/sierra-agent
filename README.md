# Sierra Outfitters agent

A deliberately small Java 21 customer-service demo. Snapshot conversion is separate from
the agent: an importer turns the supplied JSON records into standalone events in an
ephemeral PostgreSQL event store. The chat application folds that stream into its current
world and stores every conversation turn back in the same server-side log.

## Run

Prerequisites: Java 21, Docker, and an OpenAI API key. The included Maven wrapper downloads
Maven as needed.

Start the memory-backed event database:

```bash
docker compose up -d --wait
```

Convert and import the snapshots in a separate process:

```bash
./mvnw -q compile exec:java \
  -Dexec.mainClass=com.sierraoutfitters.agent.utils.seed.SeedEventsApplication
```

The import is idempotent: stable event IDs mean running it again appends no duplicates.
Inspect the stream with:

```bash
docker compose exec event-db psql -U sierra -d sierra \
  -c 'SELECT sequence, event_type, payload FROM world_events ORDER BY sequence;'
```

Provide the API key and start chat:

```bash
export OPENAI_API_KEY="your-key"
./mvnw exec:java
```

At startup, select one of the customers derived from the folded orders. That selection is
bound to the chat session, so order lookup is automatically scoped to that customer and the
agent does not ask for an email address. Next, either start a new conversation or resume one
previously created for that customer. Existing messages are replayed from database events.

For local interview use, the app also accepts a git-ignored `api_key.json` file:

```json
{"key":"your-key"}
```

Whitespace inside the local key value is ignored so a wrapped key can still be read.
`OPENAI_MODEL` may override the default `gpt-4.1-mini` model.

Stop the database with:

```bash
docker compose down
```

The PostgreSQL data directory is a Docker `tmpfs`, so its event data intentionally disappears
when the container is removed or recreated.

## Browser client

With the local database running and seeded, start the same-origin web API and frontend:

```bash
./mvnw -q compile \
  -Dexec.mainClass=com.sierraoutfitters.agent.utils.web.WebApplication \
  exec:java
```

Open `http://127.0.0.1:8080`. The browser client can select a demo customer, start or resume
their conversations, send messages, and inspect the folded tool-call trail beside the chat.
Set `PORT` to change the local port.

Local HTTP authentication is disabled by default. A hosted deployment can set either
`SIERRA_DEMO_PASSWORD` or `SIERRA_DEMO_PASSWORD_FILE`; the username is always `sierra`.

The API surface is intentionally small:

```text
GET  /api/customers
GET  /api/conversations?customerEmail=...
POST /api/conversations
GET  /api/conversations/{id}?customerEmail=...
POST /api/conversations/{id}/messages
PUT  /api/conversations/{id}/time
PUT  /api/conversations/{id}/persona
PUT  /api/conversations/{id}/behavior
```

## AWS demo

The current interview demo is deployed in AWS account `683598612439`, region
`eu-central-1`:

```text
https://d3218febzef98z.cloudfront.net
```

Retrieve its generated password through the configured AWS SSO profile:

```bash
AWS_PROFILE=AdministratorAccess-683598612439 \
aws ssm get-parameter \
  --region eu-central-1 \
  --name /sierra-agent-demo/demo-password \
  --with-decryption \
  --query Parameter.Value \
  --output text
```

Use username `sierra`. CloudFront redirects viewers to HTTPS and the EC2 security group only
accepts origin traffic from AWS's CloudFront origin-facing prefix list. Basic authentication
protects demo access and API spend; the customer selector remains an explicit simulation of
customer identity rather than production authentication.

The deployment uses a `t3.small` EC2 instance, an encrypted 8 GiB `gp3` root volume, an
attached Elastic IP, CloudFront, ECR, and two encrypted SSM parameters. PostgreSQL runs on an
EBS-backed Docker volume, so conversations survive application/container/instance restarts.
Terminating the instance deletes its root volume and conversations.

See [`deploy/aws`](deploy/aws) for the reproducible first-boot and CloudFront configuration.
These are cost-bearing AWS resources and should be removed when the demo is no longer needed.

## Process boundary

The source tree deliberately separates the interview path from supporting machinery:

```text
com.sierraoutfitters.agent
├── Application.java          console composition root
├── auth/                     selected customer identity
├── chat/                     agent orchestration and conversation fold
├── domain/                   orders and products
├── events/                   immutable facts plus the EventStore port
├── tools/                    deterministic model tools
├── world/                    folded catalog/order projection
└── utils/
    ├── config/               API-key loading
    ├── console/              interactive selectors
    ├── db/                   JDBC/PostgreSQL adapter
    ├── eval/                 simulation and review harness
    ├── seed/                 snapshot-to-event generation
    └── web/                  HTTP and frontend host
```

For an agent-focused review, start at `Application`, then read `chat`, `tools`, `events`, and
`world`. Everything under `utils` composes, exercises, seeds, stores, or presents that path;
none of it defines the customer-service behavior.

```text
customer_orders.json ─┐
                      ├─> SeedEventsApplication ─> world_events table
product_catalog.json ─┘

world_events table ─> Application ─> WorldState.fold ─> deterministic tools
                                                        ↕
                                                   SierraAgent ─> OpenAI

customer input ─> adversary check ─┐
                                  ├─> OpenAI/tool loop ─> response gate
conversation events ─> fold ──────┘                         │
                                                            ├─> message event
typed order tool result ────> attachment projection ────────┘
```

`SnapshotEventConverter` is the only snapshot-aware class. It emits immutable event payloads
with stable IDs. `JdbcEventStore` places each payload in its own versioned row and owns the
global sequence and recorded time. `WorldState.fold` is storage-agnostic and accepts event
envelopes ordered by sequence.

The chat application never opens either snapshot. It only reads the stored stream and fails
fast when that stream is empty.

## Conversation events and replay

Conversation history is server-side state rather than a mutable list inside `SierraAgent`.
Thirteen versioned event types describe its lifecycle:

- `conversation-started.v1` binds a generated conversation ID to the selected customer.
- `customer-message-received.v1` records the customer's exact input before model execution.
- `tool-call-requested.v1` records OpenAI's call ID, tool name, and exact arguments before
  local execution.
- `tool-call-completed.v1` records the result associated with that call ID before it is
  returned to OpenAI.
- `conversation-time-overridden.v1` records a test clock instant for that conversation.
- `conversation-time-override-cleared.v1` restores the real server clock.
- `conversation-persona-set.v1` records style instructions, maximum response length, closing
  question policy, and whether basic quality checks are enabled.
- `conversation-agent-behavior-set.v1` records the server-selected operational instructions
  used for tool routing, factuality, privacy, promotion, and escalation behavior.
- `adversary-check-completed.v1` records whether the customer input passed the asynchronous
  programmatic gate and the rule names that blocked it, if any.
- `response-quality-checked.v1` records advisory length, closing-question, and malformed-tail
  results for the response that was actually returned.
- `order-attachment-produced.v1` records an order card derived from one successful completed
  tool call and associates it with an assistant message number.
- `agent-message-produced.v1` records the completed response returned to the customer.
- `conversation-escalated.v1` records a terminal human handoff with its source tool-call ID,
  operational reason, and event timestamp. Once folded, no further customer message is accepted.

`ConversationState.fold` selects events for one conversation ID and recreates both its ordered
`ChatMessage` list, per-role message counts, and structured tool-call audit records. Consumers
use those folded counts rather than rescanning the completed transcript. Tool events are intentionally not
added to the model's cross-turn message history; they remain replay and diagnostic evidence.
Before every model call, `SierraAgent` appends the new customer event and uses this freshly
folded state as OpenAI input. The Responses API loop records each requested/completed tool pair,
and after a successful call the agent appends the response event. The agent itself therefore
owns no conversation history. The web UI can override the current Pacific date/time for one
conversation; this is test configuration recorded in the same stream, not a model argument.

The basic adversary checker starts concurrently with OpenAI generation. The host waits at the
response gate only after generation, so its small programmatic cost is normally hidden behind
the model call. A failed or crashed check is fail-closed: generated prose is discarded and a
safe response is persisted instead. Passing checks do not alter the model response.

The folded clock is a `ConversationTime`, not a nullable instant. `NoTimeOverride.currentTime()`
resolves the real current instant, while `OverriddenTime.currentTime()` returns its recorded test
instant. Callers therefore use the same method without branching on whether an override exists.

The quality checker is deliberately advisory. It checks the active persona's length and closing
question policy plus one small malformed-tail heuristic, then records the outcome as an event.
It does not ask a second model to judge the first model and cannot override deterministic tool,
privacy, or promotion rules.

`PersonaConfiguration` affects communication style only. The base prompt explicitly prevents
it from overriding customer scoping, privacy, tool routing, or factuality rules. New
conversations atomically append their start and default persona events. Subsequent persona
changes append another event; no prior configuration is updated.

`AgentBehavior` is separate typed operational configuration. `SierraAgent` contains no base
prompt literal; it consumes behavior from folded conversation state. New conversations persist
the exact default behavior as an event. The web modal exposes behavior changes as an explicit
demo/backtest control; a production deployment would restrict them to an operator-controlled
release path.

Successful `lookup_order` and `list_orders` results are projected into structured order
attachments. Tools return immutable Java records, and `LanguageModel.Response` carries those
typed executions beside the generated text. JSON serialization happens only when a result is
sent back to OpenAI or persisted as a completed tool event; attachment projection never parses
JSON or switches on a tool name. For those turns, the host replaces model prose with a deterministic acknowledgement;
status, item SKUs, tracking number, and tracking link are rendered only from the attachment.
This removes the model from the final factual hop while retaining the model's tool-routing role.
The console client and evaluation harness consume the same folded attachments as the web UI.

`ConversationState.foldThrough(conversationId, events, sequence, fallbackBehavior)` rebuilds the projection at a
historical global sequence. A backtest can therefore fold to a branch point, append a different
persona or agent-behavior event in a new test stream, and compare downstream message/tool events without
rewriting the original history.

On a later application run, select the same customer and conversation. The selector only
lists conversations whose start event contains that customer's email, and `SierraAgent`
independently rejects a conversation owned by another selected customer.

Inspect persisted conversation events with:

```bash
docker compose exec event-db psql -U sierra -d sierra -c \
  "SELECT sequence, event_type, payload FROM world_events
   WHERE event_type LIKE '%message%'
      OR event_type LIKE 'conversation%'
      OR event_type LIKE 'tool-call%'
   ORDER BY sequence;"
```

This setup survives Java process restarts. It remains intentionally ephemeral at the Docker
level: `docker compose down` clears the PostgreSQL `tmpfs` and therefore all world and
conversation events.

## Agent tools

The folded world is not placed in the model prompt. The model receives five strict function
tools:

- `lookup_order(order_number)` applies the session's selected customer email internally. The
  model cannot supply or override that identity, and a failed match reveals no order or
  customer fields.
- `list_orders()` returns every order for the selected customer and has no identity or query
  parameters for the model to manipulate.
- `search_products(query)` performs deterministic term scoring over in-stock product names,
  SKUs, descriptions, and tags, then returns at most three ranked catalog results.
- `get_early_risers_code()` has no model-controlled inputs. It converts the captured current
  instant to `America/Los_Angeles`, enforces an inclusive 08:00 and exclusive 10:00 window,
  and returns a 10% code only when eligible. Codes are stable per customer and Pacific date,
  so retried tool calls are idempotent while remaining distinct between customers.
- `escalate_to_human(reason)` creates a typed terminal action when the customer requests a
  person or the available tools cannot safely resolve the issue. The OpenAI loop stops as soon
  as this tool succeeds; Java supplies the final handoff message and atomically appends it with
  the escalation event.

`OpenAiResponsesClient` owns the Responses API tool loop: it sends the tool definitions,
preserves returned output items, executes every function call locally, attaches each typed result
to its `call_id`, and repeats until the model returns text. The loop stops after five rounds
to prevent an unbounded model/tool cycle.

This keeps `SierraAgent` focused on conversation policy and event persistence, and keeps
`Application` as a thin composition root and console loop. It also means the model never
receives unrelated customer orders or the complete product catalog.

The startup menu is deliberately a demo identity selector, not real authentication: it proves
session scoping and cross-customer isolation, but it does not prove that the person at the
terminal owns the selected account. Production authentication would establish the same
`CustomerSession` from a trusted login or token instead.

## Design choices

- Event names include a schema version, such as `customer-order-imported.v1`.
- Database sequence, event ID, recorded time, type, and JSON payload form the stored envelope.
- Inserts take a short exclusive stream lock so concurrent writers cannot assign the same
  sequence. The importer writes its batch in one transaction.
- Stable IDs derived from order number or SKU make snapshot import safe to repeat.
- Folded maps preserve insertion order so rendered model context is stable across replays.
- Conversation IDs group message events without requiring mutable transcript rows.
- OpenAI call IDs pair tool requests with their exact results for execution-level replay.
- Persona and agent-behavior changes are immutable configuration events, and historical folds
  expose stable branch points for configuration backtests.
- Separate `WorldState` and `ConversationState` projections fold the same global log while
  ignoring events they do not own.
- `LanguageModel` isolates OpenAI transport, allowing deterministic fakes in conversation
  tests.
- Business facts enter model context only through scoped deterministic tool results.

This is an intentionally ephemeral local event store, not a production event platform. A
production version would use migrations, restricted database roles, durable storage,
optimistic stream concurrency, telemetry, and deterministic application tools for scoped
order lookup.

## Configuration

Local database defaults match `compose.yaml`:

```text
SIERRA_DB_URL=jdbc:postgresql://127.0.0.1:5433/sierra
SIERRA_DB_USER=sierra
SIERRA_DB_PASSWORD=sierra
```

All three can be overridden through environment variables. Port 5433 avoids conflicting with
a conventional local PostgreSQL instance on 5432.

## Tests

```bash
./mvnw test
```

The tests cover snapshot conversion and folding, strict event ordering, database-style
conversation replay into a fresh agent, conversation ownership, absence of the world from the
prompt, verified order lookup, non-disclosing lookup failure, session-scoped order listing,
product ranking, promotion boundaries and code uniqueness, conversation clock overrides,
terminal escalation, historical persona/behavior configuration, and Responses API output parsing.

## Evaluation harness

With the database running and seeded, run the end-to-end evaluation separately from the
interactive chat:

```bash
./mvnw -q \
  -Dexec.mainClass=com.sierraoutfitters.agent.utils.eval.EvaluationApplication \
  exec:java
```

The harness runs eight fixed customer-service scenarios. OpenAI simulates any required user
follow-up, and the real agent and its locally scoped tools handle the conversation. The
database event stream is the sole execution log: after each turn, the harness folds that
conversation's message and tool events to decide whether its objective is satisfied. It does
not wrap tools in a second evaluation-only recorder.

At the end, the harness exports derived evaluation artifacts under a timestamped directory:

```text
eval-logs/<timestamp>/traces.jsonl
eval-logs/<timestamp>/review.md
```

`traces.jsonl` is a portable projection of the persisted conversations, including each
conversation ID so a result can be traced back to its source events. Deterministic checks own
requirements such as correct completed tool use, cross-customer data isolation, promotion
eligibility at fixed clock values, required response facts, and conversation turn budgets.
`review.md` is an advisory LLM review of tone,
relevance, friction, and possible improvements; its suggestions should be validated against
the database events and code before they are implemented. The whole `eval-logs/` directory is
git-ignored.

The harness uses `OPENAI_MODEL` for the agent and accepts two optional model overrides:

```text
OPENAI_SIMULATOR_MODEL=gpt-4.1-mini
OPENAI_REVIEW_MODEL=gpt-4.1-mini
```

This split deliberately makes regressions reproducible without treating a model grader's
opinion as a pass/fail security or correctness oracle.
