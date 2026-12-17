# Compass

A support assistant built with Spring AI: it answers from a small knowledge base, remembers the conversation, and calls a tool to look up an order. It runs with **no model key** — and every part of the pipeline around the model is the real thing.

**Live demo:** https://compass-557t.onrender.com

**First load:** free hosting sleeps after a quiet spell, so the first visit can take up to a minute. After that it is quick.

**Code:** https://github.com/AkankshaBahe/compass

![Asking about an order, with the tool call and the retrieved passages shown](docs/images/chat.png)

## What it does

- You ask a question in the chat page.
- The question is embedded and matched against four knowledge-base documents in a vector store.
- The closest passages go into the prompt, in front of the question.
- Earlier turns in the same conversation come from chat memory.
- If the question mentions an order number, the model asks for the `orderStatus` tool. Spring AI runs it, feeds the result back, and the model answers from it.
- The reply, the passages it used, and the tool calls that actually ran are all shown in the UI.

## The Spring AI pieces it uses

| Piece | Where | What it does here |
| --- | --- | --- |
| `EmbeddingModel` | `HashingEmbeddingModel` | Turns text into a 256-dimension vector. The bundled one hashes words into buckets, so it needs no key and no download. |
| `VectorStore` | `SimpleVectorStore` | In-memory store seeded from `src/main/resources/knowledge/*.md` at startup. |
| `ChatModel` | `StubChatModel` | The model. Deterministic, rule-based, no key. |
| `ChatMemory` | `MessageWindowChatMemory` | Keeps the last 20 messages per conversation id. |
| `@Tool` + `ToolCallingManager` | `OrderTools`, `SupportService` | Tool definitions come from the annotations; the manager executes the call and appends the result to the conversation. |
| `ToolCallingChatOptions` + `MethodToolCallbackProvider` | `SupportService` | Wires the tools into the prompt's options. |

## Why a stub model, and how to swap it

A demo that needs an API key is a demo nobody can run. `StubChatModel` implements Spring AI's `ChatModel` interface with three rules: an order number triggers the tool, a tool result gets reported back, otherwise the answer quotes the best retrieved passage. Everything else in the request — the retrieved context, the memory, the tool execution loop — is Spring AI's own code, which is the part worth showing.

To point it at a real model:

1. add `org.springframework.ai:spring-ai-starter-model-openai` to `pom.xml`;
2. set `OPENAI_API_KEY`;
3. delete the `chatModel()` bean in `AssistantConfig`.

No other class changes, because nothing else knows which model is behind the interface. The same applies to embeddings: replace the `embeddingModel()` bean with a real one and retrieval quality improves without touching the service.

## The tool-calling loop, in plain terms

`SupportService.ask` is the whole story:

1. retrieve the top three passages;
2. build the prompt: earlier turns from memory, then `CONTEXT: … QUESTION: …`;
3. call the model with the tools in the options;
4. while the response asks for a tool: `toolCallingManager.executeToolCalls(prompt, response)` gives back the conversation with the tool result appended; call the model again (at most three rounds, so a looping model cannot spin forever);
5. store the question and the answer in chat memory, and return the reply with the sources and the tool calls.

The tool calls are logged by the tool itself into a request-scoped log, so the UI shows what ran rather than what the text claims.

## API

| Method | Path | What it does |
| --- | --- | --- |
| `POST` | `/api/chat` | `{"conversationId": "...", "message": "..."}` → reply, sources, tool calls, engine |
| `GET` | `/api/health` | Status and which engine is running |
| `GET` | `/api/examples` | The suggested questions the page shows |

## Design decisions worth knowing

**The pipeline is explicit, not hidden in advisors.** Spring AI's `ChatClient` with `MessageChatMemoryAdvisor` would do most of this in one line, but then the interesting part would be invisible. The service shows each step, which is also why it is easy to explain in an interview.

**Retrieval happens before the model, always.** The context is in the prompt whether or not the model uses it, and the sources are returned to the caller independently of what the model says. That means the citations are facts, not claims.

**Hashing embeddings on purpose.** A real embedding model would score better, but it needs a download or a key. The hashing model is reproducible, testable, and honest about its weakness: it matches words, not meanings, and the README says so.

**Bounded tool rounds.** Three is enough for this flow and stops a model that keeps asking for tools from hanging a request.

## Running it

```bash
cd compass
mvn spring-boot:run        # http://localhost:8080
mvn test                   # 6 tests
```

Java 21 and Maven. No key, no database, no external service.

## Tests

- the health endpoint and the engine name;
- the embedding model: same text gives the same vector, different text gives a different one, 256 dimensions, unit length;
- a refund question is answered from the `refunds` document, with the right sentence;
- an order question runs the `orderStatus` tool and answers from its result;
- two turns in one conversation are remembered (four messages in memory);
- a blank message is rejected with 400.

## Deployment

`Dockerfile` builds with Maven and runs the jar on `$PORT`. The live demo is a free container instance, so the first request after a quiet spell can take up to a minute.

## What I would add next

- Chunk the knowledge documents instead of indexing whole files, so long documents retrieve better.
- A real embedding model and pgvector behind the same `EmbeddingModel`/`VectorStore` beans.
- Streaming replies (`ChatModel.stream`), so a long answer appears as it is written.
- A second tool that writes (opening a ticket for real), with an audit trail.
- Conversation ids tied to a signed-in user instead of a browser-generated string.
