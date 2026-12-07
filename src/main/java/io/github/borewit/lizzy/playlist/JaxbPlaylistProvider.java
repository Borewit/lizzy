package io.github.borewit.lizzy.playlist;

import jakarta.xml.bind.*;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class JaxbPlaylistProvider<T> extends ProviderWithTextEncoding {
  private final Class<T> xmlClass;
  private JAXBContext jaxbContext = null;

  public static final Charset defaultXmlTextEncoding = StandardCharsets.UTF_8;

  /**
   * The highest number of bytes in which the end of an XML declaration is searched for.
   */
  private static final int XML_DECLARATION_LIMIT = 64 * 1024;

  private static final int XML_DECLARATION_CHUNK = 1024;

  /**
   * The number of bytes needed to recognise a byte order mark, or the start of an XML declaration.
   */
  private static final int XML_SIGNATURE_LENGTH = 6;

  /**
   * An EBCDIC code page, to read an XML declaration in EBCDIC.
   */
  private static final String EBCDIC = "IBM037";

  private static final Pattern ENCODING_ATTRIBUTE = Pattern.compile("[ \\t\\r\\n]encoding[ \\t\\r\\n]*=");

  /**
   * The encoding attribute of an XML declaration, with the name of the text encoding as its second group.
   */
  private static final Pattern DECLARED_ENCODING = Pattern.compile("[ \\t\\r\\n]encoding[ \\t\\r\\n]*=[ \\t\\r\\n]*([\"'])([A-Za-z][A-Za-z0-9._-]*)\\1");

  public JaxbPlaylistProvider(Class<T> xmlClass) {
    super(defaultXmlTextEncoding);
    this.xmlClass = xmlClass;
  }

  public Class<T> getXmlCLass() {
    return this.xmlClass;
  }

  private JAXBContext getJaxbContext() throws JAXBException {
    synchronized (this) {
      if (this.jaxbContext == null) {
        this.jaxbContext = JAXBContext.newInstance(this.getXmlCLass());
      }
      return this.jaxbContext;
    }
  }

  protected JAXBElement<T> unmarshal(final InputStream in) throws JAXBException, XMLStreamException {
    Unmarshaller unmarshaller = this.getJaxbContext().createUnmarshaller();
    XMLStreamReader xmlStreamReader = this.getXmlStreamReader(in, this.textEncoding.name());
    return unmarshaller.unmarshal(xmlStreamReader, this.getXmlCLass());
  }

  protected Marshaller makeMarshaller(String encoding) throws JAXBException {
    Marshaller marshaller = this.getJaxbContext().createMarshaller();
    marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
    marshaller.setProperty(Marshaller.JAXB_ENCODING, this.textEncoding.name());
    return marshaller;
  }

  public void writeTo(Object xmlPlaylist, final OutputStream out) throws IOException {
    try {
      // Marshal the playlist.
      Marshaller marshaller = makeMarshaller(this.textEncoding.name());

      marshaller.marshal(xmlPlaylist, out);
      out.flush(); // May throw IOException.
    } catch (JAXBException exception) {
      throw new IOException(exception);
    }
  }

  /**
   * Creates the reader of an XML playlist.
   * The text encoding is taken from the playlist itself, if it has a byte order mark or declares its encoding.
   * Otherwise the given text encoding is used.
   *
   * @param in       the stream to read the playlist from.
   * @param encoding the text encoding of a playlist which does not tell its text encoding.
   * @return the reader.
   * @throws XMLStreamException if the reader cannot be created.
   */
  protected XMLStreamReader getXmlStreamReader(final InputStream in, final String encoding) throws XMLStreamException {
    XMLInputFactory xmlInputFactory = XMLInputFactory.newFactory();
    xmlInputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);  // Prevent downloading DTD
    final InputStream markable = in.markSupported() ? in : new BufferedInputStream(in);
    final byte[] head;
    try {
      head = peek(markable);
    } catch (IOException e) {
      throw new XMLStreamException(e);
    }

    // The XML parser of the JDK does not detect UTF-32, and rejects a declared name like UTF8 or Cp1252 which is not in its own list
    final String told = toldEncoding(head);
    if (told != null) {
      return xmlInputFactory.createXMLStreamReader(markable, told);
    }

    // Passing a text encoding overrules the one the playlist declares: a declared encoding which is not known is left to the XML parser to report
    // The same goes for a declaration which does not end within the bytes looked at: it may still declare an encoding
    return tellsTextEncoding(head) || isUnfinishedXmlDeclaration(head)
      ? xmlInputFactory.createXMLStreamReader(markable)
      : xmlInputFactory.createXMLStreamReader(markable, encoding);
  }

  /**
   * Reads the start of an XML document, up to the end of its XML declaration if it has one.
   * The stream is left at the position it had.
   *
   * @param in a stream which supports mark and reset.
   * @return the first bytes of the document.
   * @throws IOException if any I/O error occurs.
   */
  static byte[] peek(final InputStream in) throws IOException {
    final byte[] head = new byte[XML_DECLARATION_LIMIT];
    int length = 0;
    // The two bytes which end an XML declaration, known once the start of the document is read
    int[] end = null;
    int searched = 0;
    in.mark(XML_DECLARATION_LIMIT);
    try {
      int read;
      // Stop as soon as possible: a stream may not have more to give yet
      search:
      while (length < head.length && (read = in.read(head, length, Math.min(XML_DECLARATION_CHUNK, head.length - length))) > 0) {
        length += read;
        if (length < XML_SIGNATURE_LENGTH) {
          continue;
        }
        if (end == null) {
          final byte[] signature = Arrays.copyOf(head, XML_SIGNATURE_LENGTH);
          if (!startsWithXmlDeclaration(declarationText(signature))) {
            break;
          }
          end = isEbcdic(signature) ? new int[] {0x6F, 0x6E} : new int[] {'?', '>'};
        }
        // Only the bytes which were not searched yet are searched
        for (; searched + 1 < length; searched++) {
          if ((head[searched] & 0xFF) == end[0] && (head[searched + 1] & 0xFF) == end[1]) {
            break search;
          }
        }
      }
    } finally {
      in.reset();
    }
    return Arrays.copyOf(head, length);
  }

  /**
   * Tests if the XML parser can find the text encoding of an XML document in the document itself.
   * The stream is left at the position it had.
   *
   * @param in a stream which supports mark and reset.
   * @return <code>true</code> if the document tells its text encoding.
   * @throws IOException if any I/O error occurs.
   * @see #tellsTextEncoding(byte[])
   */
  static boolean tellsTextEncoding(final InputStream in) throws IOException {
    return tellsTextEncoding(peek(in));
  }

  /**
   * Tests if the XML parser can find the text encoding of an XML document in the document itself:
   * it starts with a byte order mark, starts with an XML declaration in UTF-16, or declares its encoding.
   * An XML declaration in EBCDIC is read as well.
   *
   * @param head the first bytes of the document, up to the end of its XML declaration if it has one.
   * @return <code>true</code> if the document tells its text encoding.
   */
  static boolean tellsTextEncoding(final byte[] head) {
    if (startsWith(head, 0xEF, 0xBB, 0xBF) || startsWith(head, 0xFE, 0xFF) || startsWith(head, 0xFF, 0xFE)) {
      // Byte order mark
      return true;
    }
    if (startsWith(head, '<', 0, '?', 0) || startsWith(head, 0, '<', 0, '?')) {
      // UTF-16 without byte order mark: the document shall have an XML declaration
      return true;
    }
    final String text = declarationText(head);
    if (!startsWithXmlDeclaration(text)) {
      return false;
    }
    final int end = text.indexOf("?>");
    // A declaration without end within the limit is not well-formed: the XML parser reports it
    return ENCODING_ATTRIBUTE.matcher(end < 0 ? text : text.substring(0, end)).find();
  }

  /**
   * Gives the text encoding an XML document tells itself, in order of precedence:
   * by its byte order mark, by the first characters of a document in UTF-16 or UTF-32, or by its XML declaration.
   *
   * @param head the first bytes of the document, up to the end of its XML declaration if it has one.
   * @return the name of the text encoding to read the document with,
   * <code>null</code> if the document does not tell its text encoding, or declares one which is not supported.
   */
  static String toldEncoding(final byte[] head) {
    final String utf32 = utf32Encoding(head);
    if (utf32 != null) {
      return utf32;
    }
    if (startsWith(head, 0xEF, 0xBB, 0xBF)) {
      return StandardCharsets.UTF_8.name();
    }
    if (startsWith(head, 0xFE, 0xFF) || startsWith(head, 0xFF, 0xFE)) {
      // The decoder reads the byte order mark
      return StandardCharsets.UTF_16.name();
    }
    if (startsWith(head, '<', 0, '?', 0)) {
      return StandardCharsets.UTF_16LE.name();
    }
    if (startsWith(head, 0, '<', 0, '?')) {
      return StandardCharsets.UTF_16BE.name();
    }
    final String text = declarationText(head);
    if (!startsWithXmlDeclaration(text)) {
      return null;
    }
    final int end = text.indexOf("?>");
    final Matcher declared = DECLARED_ENCODING.matcher(end < 0 ? text : text.substring(0, end));
    if (!declared.find()) {
      return null;
    }
    try {
      // The name may be an alias: the canonical name is understood by the XML parser
      return Charset.isSupported(declared.group(2)) ? Charset.forName(declared.group(2)).name() : null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /**
   * Recognises a UTF-32 document, by its byte order mark or its first character.
   *
   * @param head the first bytes of the document.
   * @return the name of the text encoding to read the document with, <code>null</code> if it is not UTF-32.
   */
  static String utf32Encoding(final byte[] head) {
    if (startsWith(head, 0, 0, 0xFE, 0xFF) || startsWith(head, 0xFF, 0xFE, 0, 0)) {
      // The decoder reads the byte order mark
      return "UTF-32";
    }
    if (startsWith(head, 0, 0, 0, '<')) {
      return "UTF-32BE";
    }
    if (startsWith(head, '<', 0, 0, 0)) {
      return "UTF-32LE";
    }
    return null;
  }

  private static boolean startsWith(final byte[] bytes, final int... prefix) {
    if (bytes.length < prefix.length) {
      return false;
    }
    for (int i = 0; i < prefix.length; i++) {
      if ((bytes[i] & 0xFF) != prefix[i]) {
        return false;
      }
    }
    return true;
  }

  /**
   * Gives the start of an XML document as text, to read its XML declaration.
   * The XML declaration is ASCII in every text encoding left, but EBCDIC.
   */
  private static String declarationText(final byte[] head) {
    return new String(head, isEbcdic(head) ? Charset.forName(EBCDIC) : StandardCharsets.ISO_8859_1);
  }

  /**
   * Tests for <code>&lt;?xm</code> in EBCDIC: the characters of an XML declaration are the same in every EBCDIC code page.
   */
  private static boolean isEbcdic(final byte[] head) {
    return startsWith(head, 0x4C, 0x6F, 0xA7, 0x94) && Charset.isSupported(EBCDIC);
  }

  /**
   * Tests for <code>&lt;?xml</code> followed by white space, which is not a processing instruction like <code>&lt;?xml-stylesheet ?&gt;</code>.
   */
  private static boolean startsWithXmlDeclaration(final String text) {
    return text.length() > 5 && text.startsWith("<?xml") && isXmlWhitespace(text.charAt(5));
  }

  private static boolean isUnfinishedXmlDeclaration(final byte[] bytes) {
    final String text = declarationText(bytes);
    return startsWithXmlDeclaration(text) && !text.contains("?>");
  }

  private static boolean isXmlWhitespace(final char c) {
    return c == ' ' || c == '\t' || c == '\r' || c == '\n';
  }
}
