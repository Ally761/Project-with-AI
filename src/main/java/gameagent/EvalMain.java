package gameagent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import gameagent.agent.AgentController;
import gameagent.agent.AgentReply;
import gameagent.config.AppConfig;
import gameagent.llm.LLMException;
import gameagent.model.NewsItem;
import gameagent.model.Recommendation;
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
                    answer = formatReply(agent.chat(input));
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

    private static String formatReply(AgentReply reply) {
        StringBuilder answer = new StringBuilder(reply.text());
        var context = reply.context();
        if (!context.profileChanges.isEmpty()) {
            answer.append("\n\nRemembered:\n");
            context.profileChanges.forEach(change -> answer.append("- ").append(change).append('\n'));
        }
        if (!context.recommendations.isEmpty()) {
            answer.append("\nRecommendations:\n");
            for (Recommendation recommendation : context.recommendations) {
                answer.append("- ").append(recommendation.game().name());
                if (recommendation.matchScore() >= 0) answer.append(" (match ").append(recommendation.matchScore()).append("%)");
                if (recommendation.label() != null) answer.append(" [").append(recommendation.label()).append(']');
                if (!recommendation.reason().isBlank()) answer.append(" - ").append(recommendation.reason());
                answer.append('\n');
            }
        }
        if (!context.news.isEmpty()) {
            answer.append("\nNews:\n");
            for (NewsItem item : context.news) {
                answer.append("- ").append(item.title());
                if (!item.why().isBlank()) answer.append(" - ").append(item.why());
                answer.append(" (").append(item.link()).append(")\n");
            }
        }
        if (context.playtime != null) {
            var playtime = context.playtime;
            answer.append(String.format(java.util.Locale.ROOT,
                    "\nPlaytime for %s: typical %.0f hours; for you %.0f hours (source: %s).\n",
                    playtime.game(), playtime.generalHours(), playtime.personalHours(), playtime.source()));
            if (playtime.lowHours() > 0 && playtime.highHours() > 0) {
                answer.append(String.format(java.util.Locale.ROOT, "Range: %.0f hours rushed to %.0f hours completionist.\n",
                        playtime.lowHours(), playtime.highHours()));
            }
            playtime.notes().forEach(note -> answer.append("- ").append(note).append('\n'));
        }
        if (context.calendar != null) {
            var calendar = context.calendar;
            answer.append("\nGaming calendar (starting ").append(calendar.start()).append(", ")
                    .append(calendar.weeks()).append(" weeks, ").append(calendar.mode().strategy().name()).append(" mode):\n");
            calendar.sessions().forEach(session -> answer.append("- ").append(session.date()).append(' ')
                    .append(session.start()).append("-").append(session.end()).append(": ").append(session.game()).append('\n'));
            calendar.progress().forEach(progress -> answer.append("Progress: ").append(progress.name()).append(' ')
                    .append(progress.scheduledMinutes()).append(" of ").append(progress.totalMinutes()).append(" minutes\n"));
            calendar.warnings().forEach(warning -> answer.append("Note: ").append(warning).append('\n'));
            calendar.suggestions().forEach(suggestion -> answer.append("Option: ").append(suggestion).append('\n'));
        }
        context.warnings.forEach(warning -> answer.append("\nNote: ").append(warning));
        return answer.toString().stripTrailing();
    }

    private static String requiredString(Map<String, Object> object, String field) {
        String value = Json.str(object, field);
        if (value == null) throw new IllegalArgumentException("Input JSON requires string field '" + field + "'");
        return value;
    }
}
