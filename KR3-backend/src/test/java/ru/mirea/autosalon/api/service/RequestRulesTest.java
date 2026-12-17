package ru.mirea.autosalon.api.service;

import org.junit.jupiter.api.Test;
import ru.mirea.autosalon.api.domain.RequestPriority;
import ru.mirea.autosalon.api.domain.RequestStatus;

import static org.assertj.core.api.Assertions.assertThat;

class RequestRulesTest {
    private final RequestRules rules = new RequestRules();

    @Test
    void calculatesPriorities() {
        assertThat(rules.priority(RequestStatus.NEW, true)).isEqualTo(RequestPriority.HIGH);
        assertThat(rules.priority(RequestStatus.CONFIRMED, true)).isEqualTo(RequestPriority.MEDIUM);
        assertThat(rules.priority(RequestStatus.CONFIRMED, false)).isEqualTo(RequestPriority.LOW);
        assertThat(rules.priority(RequestStatus.COMPLETED, true)).isEqualTo(RequestPriority.NONE);
    }
}
