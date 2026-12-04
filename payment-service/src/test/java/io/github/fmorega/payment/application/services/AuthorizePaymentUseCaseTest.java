package io.github.fmorega.payment.application.services;

import io.github.fmorega.payment.application.model.AuthorizePaymentCommand;
import io.github.fmorega.payment.application.model.OutboxMessage;
import io.github.fmorega.payment.application.ports.driven.InboxRepositoryPort;
import io.github.fmorega.payment.application.ports.driven.OutboxRepositoryPort;
import io.github.fmorega.payment.application.ports.driven.PaymentGatewayPort;
import io.github.fmorega.payment.application.ports.driven.PaymentRepositoryPort;
import io.github.fmorega.payment.domain.PaymentAuthorization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthorizePaymentUseCaseTest {

  @Mock
  private InboxRepositoryPort inboxRepositoryPort;

  @Mock
  private PaymentRepositoryPort paymentRepositoryPort;

  @Mock
  private PaymentGatewayPort paymentGatewayPort;

  @Mock
  private OutboxRepositoryPort outboxRepositoryPort;

  @InjectMocks
  private AuthorizePaymentUseCase useCase;

  private AuthorizePaymentCommand command;

  @BeforeEach
  void setUp() {
    UUID orderId = UUID.randomUUID();

    command = new AuthorizePaymentCommand(UUID.randomUUID(), orderId, UUID.randomUUID(),
      orderId, new BigDecimal("49.90"), "EUR", "pm_test_success");
  }

  @Test
  void shouldAuthorizePaymentAndPublishResult() {
    registerCommand();

    when(paymentRepositoryPort.findByOrderId(command.orderId())).thenReturn(Optional.empty());

    when(paymentGatewayPort.authorize(command.orderId(), command.totalAmount(),
      command.currency(), command.paymentMethodReference()))
      .thenReturn(PaymentGatewayPort.Decision.approved());

    when(paymentRepositoryPort.insert(any(PaymentAuthorization.class))).thenReturn(true);

    useCase.authorizePayment(command);

    var captor = org.mockito.ArgumentCaptor.forClass(PaymentAuthorization.class);

    verify(paymentRepositoryPort).insert(captor.capture());

    PaymentAuthorization payment = captor.getValue();

    assertEquals(command.orderId(), payment.orderId());
    assertEquals(command.totalAmount(), payment.totalAmount());
    assertEquals(PaymentAuthorization.Status.AUTHORIZED, payment.status());
    assertNull(payment.failureReason());

    verify(outboxRepositoryPort).save(argThat((OutboxMessage message) ->
      "PaymentAuthorized".equals(message.messageType())
        && command.messageId().equals(message.causationId())
        && payment.id().toString().equals(message.payload().get("paymentId"))));
  }

  @Test
  void shouldNotAuthorizePaymentAgainWhenOrderAlreadyHasAuthorization() {
    registerCommand();

    var existingPayment = new PaymentAuthorization(UUID.randomUUID(), command.orderId(),
      command.sagaId(), command.totalAmount(), command.currency(),
      command.paymentMethodReference(), PaymentAuthorization.Status.AUTHORIZED,
      null, Instant.now());

    when(paymentRepositoryPort.findByOrderId(command.orderId()))
      .thenReturn(Optional.of(existingPayment));

    useCase.authorizePayment(command);

    verifyNoInteractions(paymentGatewayPort, outboxRepositoryPort);
    verify(paymentRepositoryPort, never()).insert(any());
  }

  private void registerCommand() {
    when(inboxRepositoryPort.register(eq(command.messageId()),
      eq("AuthorizePayment"), any(Instant.class))).thenReturn(true);
  }
}
