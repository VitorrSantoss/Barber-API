package com.vitorsantos.barbearia_api.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Habilita WebSocket com o protocolo STOMP por cima.
 *
 * Endpoint de conexão: /ws (o front conecta aqui, com fallback SockJS
 * para navegadores/redes que bloqueiam WebSocket puro).
 *
 * Tópicos: tudo que começa com /topic é broadcast — qualquer cliente
 * inscrito recebe. A fila de cada barbeiro é publicada em
 * /topic/fila/{barbeiroId} (ver FilaEventListener).
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  private final List<String> origensPermitidas;

  public WebSocketConfig(@Value("${app.cors.allowed-origins}") List<String> origensPermitidas) {
    this.origensPermitidas = origensPermitidas;
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    // Broker simples em memória — suficiente para uma instância só da
    // aplicação. Com múltiplas instâncias, trocar por um broker externo
    // (RabbitMQ etc.), porque o simples não propaga mensagens entre elas.
    registry.enableSimpleBroker("/topic");
    registry.setApplicationDestinationPrefixes("/app");
  }

  /**
   * O WebSocket é só de leitura: o cliente pode se inscrever nas filas
   * (/topic/fila/{id}) e nada mais. Envios (SEND) e inscrições em outros
   * destinos são recusados.
   */
  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(new ChannelInterceptor() {
      @Override
      public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor stomp = StompHeaderAccessor.wrap(message);
        StompCommand comando = stomp.getCommand();
        if (comando == StompCommand.SEND) {
          throw new MessageDeliveryException("Envio de mensagens não é permitido");
        }
        if (comando == StompCommand.SUBSCRIBE
            && (stomp.getDestination() == null || !stomp.getDestination().matches("^/topic/fila/\\d+$"))) {
          throw new MessageDeliveryException("Destino não permitido: " + stomp.getDestination());
        }
        return message;
      }
    });
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    // As mesmas origens do CORS HTTP; a própria API (ex: /teste-websocket.html)
    // é sempre aceita por ser same-origin.
    registry.addEndpoint("/ws")
        .setAllowedOrigins(origensPermitidas.toArray(String[]::new))
        .withSockJS();
  }
}
