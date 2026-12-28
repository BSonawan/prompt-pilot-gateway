package com.smartllmgateway.config;

import com.smartllmgateway.limiter.RedisBucketBackend;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.management.ManagementFactory;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MockitoAgentConfigTest {

    @Test
    void shouldLoadByteBuddyJavaAgentViaSurefireWithoutDynamicAttachOrJavaToolOptions() {
        RedisBucketBackend mockBackend = Mockito.mock(RedisBucketBackend.class);
        assertThat(Mockito.mockingDetails(mockBackend).isMock()).isTrue();

        if (System.getProperty("surefire.test.class.path") != null) {
            List<String> jvmArgs = ManagementFactory.getRuntimeMXBean().getInputArguments();
            assertThat(jvmArgs)
                    .anyMatch(arg -> arg.startsWith("-javaagent:") && arg.contains("byte-buddy-agent"));
        }
    }
}
