package com.coderunner.executor;

import com.coderunner.model.RunRequest;
import com.coderunner.model.RunResult;

public interface CodeExecutor {

    RunResult execute(RunRequest request);
}
