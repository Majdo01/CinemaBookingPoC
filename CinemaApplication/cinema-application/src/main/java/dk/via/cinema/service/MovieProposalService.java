package dk.via.cinema.service;

import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import dk.via.cinema.repository.ScreeningRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class MovieProposalService {
    private final MovieProposalRepository movieProposalRepository;
    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final ScreeningRepository screeningRepository;

    public MovieProposalService(
            MovieProposalRepository movieProposalRepository,
            MovieVotingSessionRepository movieVotingSessionRepository,
            ScreeningRepository screeningRepository)
    {
        this.movieProposalRepository = movieProposalRepository;
        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.screeningRepository = screeningRepository;
    }

    public record MovieProposalInput(String movieTitle, String description)
    {

    }

    @Transactional
    public MovieVotingSessionEntity createAndPublishProposals(Long screeningId, List<MovieProposalInput> proposals) {

        //validating the screening id
        if (screeningId == null || screeningId <= 0) {
            throw new InvalidRequestException("Invalid screening ID.");
        }

        //validating the number of proposals
        if (proposals == null || proposals.size() != 3)
        {
            throw new InvalidRequestException("Exactly three movie proposals are required.");
        }

        //validating each movie proposals
        for (MovieProposalInput proposal:proposals)
        {
            if (proposals == null ||
                    proposal.movieTitle() == null ||
                    proposal.movieTitle.isBlank()
            )
            {
                throw new InvalidRequestException("Movie title is required.");
            }
            if (proposal.description()==null || proposal.description().isBlank())
            {
                throw new InvalidRequestException("Movie description is required");
            }

            if (proposal.movieTitle.length()>255||
            proposal.description().length()>255)
            {
                throw new InvalidRequestException("Title and description cannot exceed 255 characters.");
            }
        }

        //getting the selected screening
        ScreeningEntity screening = screeningRepository.findById(screeningId).orElseThrow(()-> new InvalidRequestException("Screening does not exist."));

        //Check whether the screening already has a voting session
        if (movieVotingSessionRepository.existsByScreening_Id(screeningId))
        {
            throw new InvalidRequestException("A voting session already exists for this screening.");
        }


        // Check whether another voting session is open
        if (movieVotingSessionRepository.existsByStatus("OPEN"))
        {
            throw new InvalidRequestException("Another voting session is already open.");
        }

        // create and save the voting session
        MovieVotingSessionEntity votingSession = new MovieVotingSessionEntity(screening);

        votingSession = movieVotingSessionRepository.save(votingSession);

        // creating movie proposal entities
        List<MovieProposalEntity> movieProposals = new ArrayList<>();

        for (MovieProposalInput proposal : proposals)
        {
            MovieProposalEntity movieProposal =
                    new MovieProposalEntity(
                            votingSession,
                            proposal.movieTitle().trim(),
                            proposal.description().trim());

            movieProposals.add(movieProposal);
        }

        // saving all movie proposals
        movieProposalRepository.saveAll(movieProposals);

        return votingSession;
    }

}
