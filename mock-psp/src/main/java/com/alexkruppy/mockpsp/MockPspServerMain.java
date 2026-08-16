package com.alexkruppy.mockpsp;

public final class MockPspServerMain {

    private MockPspServerMain() {
    }

    public static void main(String[] args) throws Exception {
        MockPspServer.Behavior behavior = parseBehavior(System.getenv("MOCK_BEHAVIOR"));
        MockPspServer server = MockPspServer.builder()
                .host(System.getenv().getOrDefault("MOCK_PSP_HOST", "0.0.0.0"))
                .port(Integer.parseInt(System.getenv().getOrDefault("MOCK_PSP_PORT", "8081")))
                .webhookBaseUrl(System.getenv().getOrDefault("WEBHOOK_BASE_URL", "http://localhost:8080"))
                .webhookSecret(System.getenv().getOrDefault("WEBHOOK_SECRET", "mock-secret"))
                .defaultBehavior(behavior)
                .build();
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        System.out.println("Mock PSP listening on port " + server.port() + " (behavior=" + behavior + ")");
        Thread.currentThread().join();
    }

    private static MockPspServer.Behavior parseBehavior(String value) {
        if (value == null || value.isBlank()) {
            return MockPspServer.Behavior.SYNC_APPROVE;
        }
        return MockPspServer.Behavior.valueOf(value.trim());
    }
}
