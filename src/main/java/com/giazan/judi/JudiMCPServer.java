package com.giazan.judi;

import com.giazan.judi.server.McpServer;
import com.giazan.judi.server.ToolDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JudiMCPServer {
    private static final Logger log = LoggerFactory.getLogger(JudiMCPServer.class);

    public static void main(String[] args) throws Exception {
        log.info("Starting JudiMCPServer");
        ToolDispatcher dispatcher = new ToolDispatcher();
        McpServer server = new McpServer(dispatcher, System.in, System.out);
        server.run();
        log.info("JudiMCPServer exited");
    }
}
