package pvrlabs.experiments.langchain4j;

import dev.langchain4j.model.chat.ChatModel;
import io.avaje.jex.Jex;
import pvrlabs.coilbase.jex.CoilBaseJexApplication;

/** Jex application with no datasource. The model is supplied by the caller. */
public final class SupportApplication extends CoilBaseJexApplication {
    private final ChatModel model;

    public SupportApplication(ChatModel model) {
        this.model = model;
    }

    @Override
    protected void registerRoutes(Jex jex) {
        var replies = new SupportReplyService(model, new SupportReplyService.Arithmetic());
        jex.get("/reply", ctx -> ctx.text(replies.reply(ctx.queryParam("q"))));
    }
}
