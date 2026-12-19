package com.csl.kafkador.service;

import com.csl.kafkador.config.ApplicationConfig;
import com.csl.kafkador.domain.Topic;
import com.csl.kafkador.domain.wrapper.AdminClusterWrapper;
import com.csl.kafkador.exception.KafkaAdminApiException;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.CreateTopicsResult;
import org.apache.kafka.common.KafkaFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.context.MessageSource;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopicServiceTest {

    private final Admin admin = mock(Admin.class);
    private final KafkaFuture<Void> topicFuture = mock(KafkaFuture.class);
    private TopicService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        ConnectionService connectionService = mock(ConnectionService.class);
        AdminClusterWrapper wrapper = mock(AdminClusterWrapper.class);
        when(wrapper.getAdmin()).thenReturn(admin);
        when(connectionService.getAdminClient("c1")).thenReturn(wrapper);

        CreateTopicsResult result = mock(CreateTopicsResult.class);
        when(result.values()).thenReturn(Map.of("orders", topicFuture));
        when(admin.createTopics(any(Collection.class))).thenReturn(result);

        service = new TopicService(
                mock(ApplicationContext.class),
                mock(ApplicationConfig.class),
                connectionService,
                mock(MessageSource.class));
    }

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    @Test
    void interruptedCreateRestoresInterruptStatusAndReportsFailure() throws Exception {
        when(topicFuture.get()).thenThrow(new InterruptedException("interrupted"));

        assertThatThrownBy(() -> service.createTopic("c1", topic()))
                .isInstanceOf(KafkaAdminApiException.class)
                .hasMessage("Topic creation interrupted: interrupted");
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void failedCreateReportsBrokerFailure() throws Exception {
        when(topicFuture.get()).thenThrow(new ExecutionException("broker unavailable", new RuntimeException("down")));

        assertThatThrownBy(() -> service.createTopic("c1", topic()))
                .isInstanceOf(KafkaAdminApiException.class)
                .hasMessageContaining("broker unavailable");
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
    }

    private static Topic topic() {
        return new Topic().setName("orders").setPartitions(1).setReplicatorFactor((short) 1);
    }
}
