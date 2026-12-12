package io.github.borewit.lizzy.playlist.jspf.json;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonJspfTrack {
  private String title;
  private String creator;
  private List<String> location;
  private String annotation;
  private Long duration; // Duration in milliseconds
  private String album; // Album name
  private Object trackNum; // Track number, a number by the specification
  private String image; // URL to cover image

  /**
   * The other properties, which are written as they were read.
   */
  private final Map<String, Object> others = new LinkedHashMap<>();

  @JsonAnyGetter
  public Map<String, Object> getOthers() {
    return others;
  }

  @JsonAnySetter
  public void setOther(final String name, final Object value) {
    others.put(name, value);
  }

  // Getters and Setters
  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getCreator() {
    return creator;
  }

  public void setCreator(String creator) {
    this.creator = creator;
  }

  public List<String> getLocation() {
    return location;
  }

  @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY) // Lizzy up to 4.2.0 wrote a single location
  public void setLocation(List<String> location) {
    this.location = location;
  }

  public String getAnnotation() {
    return annotation;
  }

  public void setAnnotation(String annotation) {
    this.annotation = annotation;
  }

  public Long getDuration() {
    return duration;
  }

  public void setDuration(Long duration) {
    this.duration = duration;
  }

  public String getAlbum() {
    return album;
  }

  public void setAlbum(String album) {
    this.album = album;
  }

  public Object getTrackNum() {
    return trackNum;
  }

  public void setTrackNum(Object trackNum) {
    this.trackNum = trackNum;
  }

  public String getImage() {
    return image;
  }

  public void setImage(String image) {
    this.image = image;
  }
}
