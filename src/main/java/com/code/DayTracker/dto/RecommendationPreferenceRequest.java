package com.code.DayTracker.dto;
import com.code.DayTracker.models.MediaType;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.util.List;
public record RecommendationPreferenceRequest(@Size(max=12) List<@Size(max=40) @Pattern(regexp="[^|]*") String> genres,@Size(max=4) List<MediaType> formats){}
