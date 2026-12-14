package com.portfolio.domain.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.reference.dto.BudgetPeriodCreateRequest;
import com.portfolio.domain.api.reference.dto.BudgetPeriodResponse;
import com.portfolio.domain.api.reference.dto.BudgetPeriodUpdateRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.reference.entity.BudgetPeriodEntity;
import com.portfolio.domain.reference.repository.BudgetPeriodRepository;
import com.portfolio.domain.reference.service.impl.BudgetPeriodServiceImpl;
import com.portfolio.domain.reference.support.BudgetPeriodStatuses;
import com.portfolio.domain.reference.support.SingleCurrencyPolicy;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class BudgetPeriodServiceTest {

    private static final UUID PERIOD_ID = UUID.fromString("00000000-0000-4000-8000-000000000301");

    @Mock
    private BudgetPeriodRepository periods;

    @InjectMocks
    private BudgetPeriodServiceImpl service;

    @Test
    void v1KeepsSingleCurrencyAndSkipsCurrencyReferenceData() {
        assertThat(SingleCurrencyPolicy.MULTI_CURRENCY).isFalse();
        new SingleCurrencyPolicy();
    }

    @Test
    void createDefaultsStatusToOpen() {
        when(periods.existsByCode("FY2027")).thenReturn(false);
        when(periods.save(any(BudgetPeriodEntity.class))).thenAnswer(invocation -> {
            BudgetPeriodEntity entity = invocation.getArgument(0);
            entity.setId(PERIOD_ID);
            return entity;
        });

        BudgetPeriodResponse created = service.create(new BudgetPeriodCreateRequest(
                "FY2027", "Next year", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), null));

        assertThat(created.status()).isEqualTo(BudgetPeriodStatuses.OPEN);
        assertThat(created.code()).isEqualTo("FY2027");
    }

    @Test
    void createRejectsEndBeforeStart() {
        assertThatThrownBy(() -> service.create(new BudgetPeriodCreateRequest(
                        "FY2027",
                        "Broken",
                        LocalDate.of(2027, 12, 31),
                        LocalDate.of(2027, 1, 1),
                        "OPEN")))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("INVALID_PERIOD");
        verify(periods, never()).save(any());
    }

    @Test
    void createRejectsUnknownStatus() {
        when(periods.existsByCode("FY2027")).thenReturn(false);

        assertThatThrownBy(() -> service.create(new BudgetPeriodCreateRequest(
                        "FY2027",
                        "Next year",
                        LocalDate.of(2027, 1, 1),
                        LocalDate.of(2027, 12, 31),
                        "LOCKED")))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("INVALID_STATUS");
    }

    @Test
    void updateNormalizesStatus() {
        BudgetPeriodEntity entity = period();
        when(periods.findById(PERIOD_ID)).thenReturn(Optional.of(entity));
        when(periods.existsByCodeAndIdNot("FY2026", PERIOD_ID)).thenReturn(false);
        when(periods.save(entity)).thenReturn(entity);

        BudgetPeriodResponse updated = service.update(
                PERIOD_ID,
                new BudgetPeriodUpdateRequest(
                        "FY2026",
                        "Budget 2026",
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 12, 31),
                        "closed"));

        assertThat(updated.status()).isEqualTo(BudgetPeriodStatuses.CLOSED);
    }

    @Test
    void deleteRejectsWhenScenarioReferencesPeriod() {
        when(periods.findById(PERIOD_ID)).thenReturn(Optional.of(period()));
        when(periods.countScenarioReferences(PERIOD_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(PERIOD_ID))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        verify(periods, never()).delete(any());
    }

    @Test
    void deleteRemovesUnreferencedPeriod() {
        BudgetPeriodEntity entity = period();
        when(periods.findById(PERIOD_ID)).thenReturn(Optional.of(entity));
        when(periods.countScenarioReferences(PERIOD_ID)).thenReturn(0L);

        service.delete(PERIOD_ID);

        verify(periods).delete(entity);
        verify(periods).flush();
    }

    private static BudgetPeriodEntity period() {
        BudgetPeriodEntity entity = new BudgetPeriodEntity();
        entity.setId(PERIOD_ID);
        entity.setCode("FY2026");
        entity.setName("Budget 2026");
        entity.setStartsOn(LocalDate.of(2026, 1, 1));
        entity.setEndsOn(LocalDate.of(2026, 12, 31));
        entity.setStatus(BudgetPeriodStatuses.OPEN);
        return entity;
    }
}
