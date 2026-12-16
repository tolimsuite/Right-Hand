package com.righthand.sandbox.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

public final class SandboxCommandScript {
    public static final String RESULT_SENTINEL = "__RIGHT_HAND_COMMAND_RESULT__";

    private SandboxCommandScript() {
    }

    public static String build(
            ObjectMapper objectMapper, String command, int timeoutSeconds, int maxOutputChars) {
        String commandJson;
        String commandJsonLiteral;
        try {
            commandJson = objectMapper.writeValueAsString(command);
            commandJsonLiteral = objectMapper.writeValueAsString(commandJson);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Sandbox command could not be encoded.", exception);
        }
        return String.join("\n",
                "import json",
                "import subprocess",
                "",
                "_command = json.loads(" + commandJsonLiteral + ")",
                "_timeout = " + timeoutSeconds,
                "_max_output = " + maxOutputChars,
                "",
                "def _as_text(_value):",
                "    if _value is None:",
                "        return \"\"",
                "    if isinstance(_value, bytes):",
                "        return _value.decode(\"utf-8\", \"replace\")",
                "    return _value",
                "",
                "try:",
                "    _completed = subprocess.run(",
                "        [\"/bin/bash\", \"-lc\", _command],",
                "        capture_output=True,",
                "        text=True,",
                "        encoding=\"utf-8\",",
                "        errors=\"replace\",",
                "        timeout=_timeout,",
                "    )",
                "    _exit_code = _completed.returncode",
                "    _stdout = _completed.stdout or \"\"",
                "    _stderr = _completed.stderr or \"\"",
                "    _timed_out = False",
                "except subprocess.TimeoutExpired as _timeout_error:",
                "    _exit_code = None",
                "    _stdout = _as_text(_timeout_error.stdout)",
                "    _stderr = _as_text(_timeout_error.stderr)",
                "    _timed_out = True",
                "",
                "print(\"" + RESULT_SENTINEL + "\" + json.dumps({",
                "    \"exitCode\": _exit_code,",
                "    \"stdout\": _stdout[:_max_output],",
                "    \"stderr\": _stderr[:_max_output],",
                "    \"stdoutTruncated\": len(_stdout) > _max_output,",
                "    \"stderrTruncated\": len(_stderr) > _max_output,",
                "    \"timedOut\": _timed_out,",
                "}, ensure_ascii=False))",
                "");
    }
}
