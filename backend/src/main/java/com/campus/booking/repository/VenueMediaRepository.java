package com.campus.booking.repository;

import com.campus.booking.entity.VenueMedia;
import com.campus.booking.entity.VenueMediaType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VenueMediaRepository extends JpaRepository<VenueMedia, Long> {

    List<VenueMedia> findByVenueIdOrderByMediaTypeAscDisplayOrderAscIdAsc(Long venueId);

    List<VenueMedia> findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(Long venueId, VenueMediaType mediaType);

    Optional<VenueMedia> findByIdAndVenueId(Long id, Long venueId);

    Optional<VenueMedia> findFirstByVenueIdAndMediaTypeAndIsPrimaryTrue(Long venueId, VenueMediaType mediaType);

    Optional<VenueMedia> findFirstByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(Long venueId, VenueMediaType mediaType);
}
