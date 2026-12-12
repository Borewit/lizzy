package io.github.borewit.lizzy.playlist.jspf.json;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonJspfPlaylist {

  private String title;
  private String creator;
  private String annotation;
  private String info;
  private String location;

  private List<JsonJspfTrack> tracks = new LinkedList<JsonJspfTrack>();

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

  public String getAnnotation() {
    return annotation;
  }

  public void setAnnotation(String annotation) {
    this.annotation = annotation;
  }

  public String getInfo() {
    return info;
  }

  public void setInfo(String info) {
    this.info = info;
  }

  public String getLocation() {
    return location;
  }

  public void setLocation(String location) {
    this.location = location;
  }

  @JsonProperty("track")
  public List<JsonJspfTrack> getTracks() {
    return tracks;
  }

  @JsonProperty("track")
  @JsonAlias("tracks") // As written by Lizzy up to 4.2.0
  public void setTracks(List<JsonJspfTrack> tracks) {
    this.tracks = tracks;
  }
}

