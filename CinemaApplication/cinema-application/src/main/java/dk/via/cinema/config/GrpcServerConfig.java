package dk.via.cinema.config;

import dk.via.cinema.service.AdminAuthenticationGrpcService;
import dk.via.cinema.service.MovieCatalogueGrpcService;
import dk.via.cinema.service.MovieProposalGrpcService;
import dk.via.cinema.service.MovieVoteGrpcService;
import dk.via.cinema.service.ScreeningGrpcService;
import dk.via.cinema.service.VotingResultsGrpcService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class GrpcServerConfig {

  private static final Logger log =
      LoggerFactory.getLogger(GrpcServerConfig.class);

  private final int port;

  public GrpcServerConfig(@Value("${grpc.server.port:9090}") int port) {
    this.port = port;
  }

  @Bean(destroyMethod = "shutdown")
  public Server grpcServer(
          ScreeningGrpcService screeningGrpcService,
          MovieProposalGrpcService movieProposalGrpcService,
          MovieVoteGrpcService movieVoteGrpcService,
          MovieCatalogueGrpcService movieCatalogueGrpcService,
          VotingResultsGrpcService votingResultsGrpcService,
          AdminAuthenticationGrpcService adminAuthenticationGrpcService
  ) throws IOException {

    Server server = ServerBuilder
            .forPort(port)
            .addService(screeningGrpcService)
            .addService(movieProposalGrpcService)
            .addService(movieVoteGrpcService)
            .addService(movieCatalogueGrpcService)
            .addService(votingResultsGrpcService)
            .addService(adminAuthenticationGrpcService)
            .build();

    server.start();

    log.info("gRPC server started on port {}", port);

    return server;
  }

}
