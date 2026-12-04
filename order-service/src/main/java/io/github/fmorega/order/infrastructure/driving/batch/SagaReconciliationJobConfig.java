package io.github.fmorega.order.infrastructure.driving.batch;

import io.github.fmorega.order.application.ports.driving.ReconcileSagasServicePort;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class SagaReconciliationJobConfig {

  @Bean
  public Job sagaReconciliationJob(
    JobRepository jobRepository,
    @Qualifier("sagaReconciliationStep") Step sagaReconciliationStep) {

    return new JobBuilder("sagaReconciliationJob", jobRepository)
      .start(sagaReconciliationStep)
      .build();
  }

  @Bean
  public Step sagaReconciliationStep(
    JobRepository jobRepository,
    @Qualifier("transactionManager") PlatformTransactionManager transactionManager,
    ReconcileSagasServicePort reconcileSagasServicePort,
    @Value("${app.reconciliation.stale-after-minutes:5}") int staleAfterMinutes,
    @Value("${app.reconciliation.batch-size:100}") int batchSize) {

    return new StepBuilder("sagaReconciliationStep", jobRepository)
      .tasklet((contribution, chunkContext) -> {
        reconcileSagasServicePort.reconcile(staleAfterMinutes, batchSize);
        return RepeatStatus.FINISHED;
      }, transactionManager)
      .build();
  }
}
