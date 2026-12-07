package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.grpc.EmptyRequest;
import dk.via.cinema.grpc.Movie;
import dk.via.cinema.grpc.MovieCatalogueServiceGrpc;
import dk.via.cinema.grpc.MovieList;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MovieCatalogueGrpcService
    extends MovieCatalogueServiceGrpc.MovieCatalogueServiceImplBase {

  private static final Logger log =
      LoggerFactory.getLogger(MovieCatalogueGrpcService.class);

  private final MovieService movieService;

  public MovieCatalogueGrpcService(MovieService movieService) {
    this.movieService = movieService;
  }

  @Override
  public void listMovies(
      EmptyRequest request,
      StreamObserver<MovieList> responseObserver) {

    try {
      MovieList.Builder result = MovieList.newBuilder();

      for (MovieEntity movie : movieService.listMovies()) {
        result.addMovies(Movie.newBuilder()
            .setId(movie.getId() == null ? 0L : movie.getId())
            .setTitle(movie.getTitle())
            .build());
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (Exception exception) {
      log.error("Listing the movie catalogue failed", exception);
      responseObserver.onError(Status.INTERNAL
          .withDescription("The movie catalogue could not be loaded.")
          .asRuntimeException());
    }
  }
}
