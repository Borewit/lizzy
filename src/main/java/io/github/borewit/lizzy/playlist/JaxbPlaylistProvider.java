package io.github.borewit.lizzy.playlist;

import jakarta.xml.bind.*;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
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

    // The XML parser of the JDK does not detect UTF-32
    final String utf32 = utf32Encoding(head);
    if (utf32 != null) {
      return xmlInputFactory.createXMLStreamReader(markable, utf32);
    }

    // Passing a text encoding overrules the one the playlist declares
    return tellsTextEncoding(head) ? xmlInputFactory.createXMLStreamReader(markable) : xmlInputFactory.createXMLStreamReader(markable, encoding);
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
    final ByteArrayOutputStream head = new ByteArrayOutputStream();
    final byte[] chunk = new byte[XML_DECLARATION_CHUNK];
    in.mark(XML_DECLARATION_LIMIT);
    try {
      int read;
      // Stop as soon as possible: a stream may not have more to give yet
      while (head.size() < XML_DECLARATION_LIMIT
        && (read = in.read(chunk, 0, Math.min(chunk.length, XML_DECLARATION_LIMIT - head.size()))) > 0) {
        head.write(chunk, 0, read);
        if (head.size() >= XML_SIGNATURE_LENGTH && !isUnfinishedXmlDeclaration(head.toByteArray())) {
          break;
        }
      }
    } finally {
      in.reset();
    }
    return head.toByteArray();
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
    if (startsWith(head, 0x4C, 0x6F, 0xA7, 0x94) && Charset.isSupported(EBCDIC)) {
      // "<?xm" in EBCDIC: the characters of an XML declaration are the same in every EBCDIC code page
      return new String(head, Charset.forName(EBCDIC));
    }
    return new String(head, StandardCharsets.ISO_8859_1);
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
