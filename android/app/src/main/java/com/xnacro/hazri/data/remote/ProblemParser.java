package com.xnacro.hazri.data.remote;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Extracts RFC 7807 ProblemDetail {@code code} and {@code detail} from error responses.
 */
public final class ProblemParser {

    public static final class ProblemInfo {
        public final String code;
        public final String detail;
        public final int status;

        public ProblemInfo(String code, String detail, int status) {
            this.code = code;
            this.detail = detail;
            this.status = status;
        }
    }

    private static final Gson GSON = new Gson();

    private ProblemParser() {
    }

    public static ProblemInfo parse(Response<?> response) {
        int status = response != null ? response.code() : 0;
        if (response == null) {
            return new ProblemInfo("NETWORK_ERROR", "Unable to reach server", 0);
        }
        try (ResponseBody err = response.errorBody()) {
            if (err == null) {
                return new ProblemInfo("HTTP_" + status, response.message(), status);
            }
            String raw = err.string();
            JsonObject obj = GSON.fromJson(raw, JsonObject.class);
            if (obj == null) {
                return new ProblemInfo("HTTP_" + status, "Request failed (" + status + ")", status);
            }
            String code = obj.has("code") && !obj.get("code").isJsonNull()
                    ? obj.get("code").getAsString()
                    : "HTTP_" + status;
            String detail = obj.has("detail") && !obj.get("detail").isJsonNull()
                    ? obj.get("detail").getAsString()
                    : "Request failed (" + status + ")";
            return new ProblemInfo(code, detail, status);
        } catch (Exception ex) {
            return new ProblemInfo("HTTP_" + status, "Request failed (" + status + ")", status);
        }
    }
}
