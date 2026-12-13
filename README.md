[![CI](https://github.com/Borewit/lizzy/actions/workflows/ci.yml/badge.svg)](https://github.com/Borewit/lizzy/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.borewit/lizzy)](https://central.sonatype.com/artifact/io.github.borewit/lizzy)
[![javadoc](https://javadoc.io/badge2/io.github.borewit/lizzy/javadoc.svg)](https://javadoc.io/doc/io.github.borewit/lizzy)

# Lizzy

Lizzy is an open source Java library allowing to parse, create, edit,
convert and save almost any type of [multimedia playlist](https://en.wikipedia.org/wiki/Playlist).

Two versatile command-line tools are also available at [Lizzy Transcode](https://github.com/Borewit/lizzy-transcode).

Lizzy is used by [listFix()](https://github.com/Borewit/listFix), an application which repairs the broken entries of playlists.

## Origin

Lizzy has been forked from [sourceforge.net/projects/lizzy](https://sourceforge.net/projects/lizzy/)

## Features

* Automatic detection of the type of input playlist
* Information on playlist format support by some media players (input and output)
* Physical access to the individual contents of a playlist is not required (performed on demand)
* Information on playlist items (media contents): MIME type, length, duration, width/height
* Powerful yet simple generic playlist representation
* Direct handling of a given specific playlist type (e.g. ASX, WPL) is possible
* Playlist normalization (empty items removal, simplification, reduction)

## Supported Playlist Formats

| Extension                       | Playlist type                                                                                                                                                            | Text encoding                     |
|---------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------|
| `.asx`, `.wmx`, `.wvx`, `.wax`  | [Advanced Stream Redirector (ASX)](https://en.wikipedia.org/wiki/Advanced_Stream_Redirector)                                                                             | XML, written as US-ASCII          |
| `.atom`, `.xml`                 | [Atom Document](https://en.wikipedia.org/wiki/Atom_(web_standard)), [RFC4287](https://www.ietf.org/rfc/rfc4287.txt)                                                      | XML                               |
| `.b4s`, `.bpl`                  | Winamp playlist versions 3 and later                                                                                                                                     | XML                               |
| `.jspf`                         | [JSPF is JSON XSPF](https://www.xspf.org/jspf)                                                                                                                           | JSON, written as UTF-8            |
| `.m3u`, `.m4u`, `.ram`          | [Winamp M3U](https://en.wikipedia.org/wiki/M3U), [Real Audio Metadata (RAM)](https://en.wikipedia.org/wiki/RealAudio#File_extensions)                                    | windows-1252, see below           |
| `.m3u8`                         | [Winamp M3U](https://en.wikipedia.org/wiki/M3U) in UTF-8                                                                                                                 | UTF-8, see below                  |
| `.mpcpl`                        | [Media Player Classic](https://en.wikipedia.org/wiki/Media_Player_Classic) Playlist                                                                                      | UTF-8, see below                  |
| `.pla`                          | iRiver iQuickList File                                                                                                                                                   | Binary, file names in UTF-16BE    |
| `.plist`, `.xml`                | [Property list](https://en.wikipedia.org/wiki/Property_list), [iTunes Library File](https://www.xml.com/pub/a/2004/11/03/itunes.html)                                    | XML, written as UTF-8             |
| `.plp`                          | Sansa Playlist File                                                                                                                                                      | UTF-16LE, see below               |
| `.pls`                          | [Winamp PLSv2 Playlist](https://en.wikipedia.org/wiki/PLS_(file_format))                                                                                                 | UTF-8, see below                  |
| `.rmp`                          | [Real Metadata Package (RMP)](https://extension.informer.com/rmp/)                                                                                                       | XML, written as US-ASCII          |
| `.rss`, `.xml`                  | [RSS Document](https://en.wikipedia.org/wiki/RSS)                                                                                                                        | XML                               |
| `.smil`, `.smi`                 | [Synchronized Multimedia Integration Language (SMIL)](https://en.wikipedia.org/wiki/Synchronized_Multimedia_Integration_Language), [W3C](https://www.w3.org/AudioVideo/) | XML                               |
| `.wpl`                          | [Windows Media Player Playlist (WPL)](https://en.wikipedia.org/wiki/Windows_Media_Player_Playlist)                                                                       | XML                               |
| `.xspf`                         | [XML Shareable Playlist Format (XSPF)](https://xspf.org/)                                                                                                                | XML                               |

### Text encoding

An XML playlist is read in the text encoding given by its byte order mark or its XML declaration.
If it gives none, it is read in UTF-8, except ASX and RMP, which are read as US-ASCII.
It is written in UTF-8, unless the table says otherwise, or another text encoding has been set with `setTextEncoding` on the provider.

A text playlist (M3U, M3U8, PLS, MPCPL and PLP) is read in the text encoding given by its byte order mark.
Without byte order mark, the text encoding is detected:
* An M3U playlist with non-ASCII characters which is valid UTF-8 is read as UTF-8.
* An M3U8, PLS or MPCPL playlist which is not valid UTF-8 is read as windows-1252.
* A PLP playlist is read as UTF-16LE or UTF-16BE, depending on its first character, or as UTF-8 or windows-1252 if it is not UTF-16.

An M3U, PLS, MPCPL or PLP playlist is written in the text encoding it has been read in, with its byte order mark, and a new playlist in the text encoding of the table.
An M3U8 playlist is always written as UTF-8 without byte order mark, whatever text encoding it has been read in.

Writing never changes the text encoding of a playlist to make its text fit, nothing is written instead:
* Text which the text encoding cannot represent fails with an `UnmappableTextException`, which gives the entry.
* Text which would be read back as other text fails with an `AmbiguousTextException`, a kind of `UnmappableTextException`.
  For example `Ã©.mp3` in windows-1252 without byte order mark has the bytes of `é.mp3` in UTF-8, and would be read back as such.

Such a playlist can be written as M3U8, or in a text encoding set with `setTextEncoding`, with a byte order mark where needed.
`setUtf8Fallback(true)` on an M3U playlist, which writes it as UTF-8 with byte order mark if its text encoding cannot represent its text, is deprecated:
it changes the text encoding of the whole playlist, which damages the other entries of a playlist which is in another text encoding than the one it has been read in.

## License

Lizzy is licensed through a MIT licensing model: see the text [LICENSE.txt](LICENSE.txt).

## Download

Lizzy Maven artifacts are published to [mvnrepository.com](https://mvnrepository.com/artifact/io.github.borewit/lizzy).

Check the [GitHub releases](https://github.com/Borewit/lizzy/releases) page.

## Getting started

Example application, using Lizzy, to read a playlist provided via command line argument, and print the playlist media
(track) sources:

```java
package io.github.borewit.lizzy.example;

import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import io.github.borewit.lizzy.playlist.SpecificPlaylistFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class ReadPlaylistExample {
  public static void main(String[] args) throws IOException {
    Path playlistPath = Paths.get(System.getProperty("user.dir"), "samples", "asx", "test01.asx");
    SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(playlistPath);
    if (specificPlaylist == null) {
      System.exit(-1);
    }
    specificPlaylist.toPlaylist().getRootSequence().getComponents().forEach(component -> {
      if (component instanceof Media media) {
        System.out.printf("Media with content-source=%s\n", media.getSource().toString());
      }
    });
  }
}

```

## Documentation

[JavaDoc of released versions](https://javadoc.io/doc/io.github.borewit/lizzy)

## Build

Lizzy is built with the [Gradle wrapper](https://docs.gradle.org/current/userguide/gradle_wrapper.html), which downloads the right Gradle version itself.
The only requirement is a Java JDK, version 17 or later, to run Gradle, either on the `PATH` or set with `JAVA_HOME`.
The build compiles with a JDK 17 [toolchain](https://docs.gradle.org/current/userguide/toolchains.html), which Gradle downloads if it is not installed.
The library is compiled for Java 11, the lowest version its JAXB dependency runs on.

Build the library and run the tests:

```shell
./gradlew build
```

The JAXB classes of the XML playlist formats are generated from the XML schemas in `src/main/schema` as part of the build.

### Publish to the local Maven repository

```shell
./gradlew clean publishToMavenLocal
```

### Release

A release is published to Maven Central by publishing the draft release on GitHub, see [RELEASING.md](RELEASING.md).
