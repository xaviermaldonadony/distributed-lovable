package com.example.distributed_lovable.intelligence_service.llm;

import com.example.distributed_lovable.intelligence_service.client.WorkspaceClient;
import com.example.distributed_lovable.intelligence_service.security.SecurityContextRunner;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.core.Authentication;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class CodeGenerationTools {

    //    private final ProjectFileService projectFileService;
    private final Long projectId;
    WorkspaceClient workspaceClient;
    // Tool calls run on Reactor worker threads with no SecurityContext, so the caller's identity is passed in.
    Authentication authentication;

    @Tool(name = "read_files",
            description = "Read the content of files. Only input the file names present inside the FILE_TREE. DO NOT input any path which is not present under the FILE_TREE.")
    public List<String> readFiles(
            @ToolParam(description = "List of relative paths (e.g., ['src/App.tsx'])")
            List<String> paths) {

        List<String> result = new ArrayList<>();

        for (String path : paths) {
            String cleanPath = path.startsWith("/") ? path.substring(1) : path;

            log.info("Requested file: {}", cleanPath);

            String content = SecurityContextRunner.callAs(authentication,
                    () -> workspaceClient.getFileContent(projectId, cleanPath));

            result.add(String.format(
                    "--- START OF FILE: %s ---\n%s\n--- END OF FILE ---",
                    cleanPath, content
            ));

        }

        return result;
    }

}
