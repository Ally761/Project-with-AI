package gameagent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import gameagent.agent.AgentController;
import gameagent.config.AppConfig;
import gameagent.llm.LLMException;
import gameagent.util.Json;

/** Persistent JSON-lines entry point used by the KUMA evaluation runner. */
public final class EvalMain {
    private EvalMain() {}

    public static void main(String[] args) {
        if (args.length != 1 || !"--eval-session".equals(args[0])) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
        }

        try {
            AppConfig config = AppConfig.load(Path.of(".env"));
            AgentController agent = AppContext.fromConfig(config, System.err::println);
            runSession(agent);
        } catch (Exception error) {
            System.err.println("Evaluation session failed: " + error.getMessage());
            System.exit(1);
        }
    }

    private static void runSession(AgentController agent) throws Exception {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(System.out, true, StandardCharsets.UTF_8)) {
            String line;
            while ((line = in.readLine()) != null) {
                Map<String, Object> request = Json.parseObject(line);
                String id = requiredString(request, "id");
                String input = requiredString(request, "input");

                final String answer;
                try {
                    answer = agent.chat(input).text();
                } catch (LLMException error) {
                    System.err.println("Agent failed for input " + id + ": " + error.getMessage());
                    throw error;
                }

                Map<String, Object> response = new LinkedHashMap<>();
                response.put("id", id);
                response.put("output", answer);
                // This dependency-free build does not include an OTLP exporter.
                response.put("telemetry_export_ok", false);
                out.println(Json.stringify(response));
                if (out.checkError()) throw new IllegalStateException("Response pipe closed");
            }
        }
    }

    private static String requiredString(Map<String, Object> object, String field) {
        String value = Json.str(object, field);
        if (value == null) throw new IllegalArgumentException("Input JSON requires string field '" + field + "'");
        return value;
    }
}
