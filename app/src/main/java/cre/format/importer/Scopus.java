package cre.format.importer;
 
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.opencsv.CSVReader;

import cre.CRELogger;
import cre.data.type.abs.CRType;
import cre.store.mm.CRType_MM;
import cre.store.mm.PubType_MM;

public class Scopus extends ImportReader  {

	static Pattern sScopus_matchEMail = Pattern.compile ("\\s(\\S+@\\w+(\\.\\w+)+)\\W*");
	
	static Pattern sScopus_matchBlock = Pattern.compile ("^([A-Y ]+)(\\: )(.*)");
	
	static List<Pattern> sScopus_matchPAG  = new ArrayList<Pattern>() {
		private static final long serialVersionUID = 1L;
	{
		add(Pattern.compile ("p\\. ([0-9]+)$"));
		add(Pattern.compile ("p\\. ([0-9]+)[\\.;,]"));
		add(Pattern.compile ("pp\\. ([0-9]+)\\-[0-9]+[\\.;,]"));
		add(Pattern.compile ("pp\\. ([0-9]+)\\-[0-9]+$"));
	}};
	
	static List<Pattern> sScopus_matchVOL = new ArrayList<Pattern>() {
		private static final long serialVersionUID = 1L;
	{
		add(Pattern.compile ("([0-9]+)"));
		add(Pattern.compile ("([0-9]+) \\([0-9]+\\)"));
		add(Pattern.compile ("([0-9]+) \\([0-9]+\\-[0-9]+\\)"));
	}};

	static Pattern sScopus_matchAuthor = Pattern.compile ("^([^,]+),([ A-Z\\-\\.]+\\.),(.*)");
	static Pattern sScopus_matchYearTitle = Pattern.compile ("(.*?)\\((\\d{4})\\)(.*)");
	/*
	 * Recent Scopus exports put the year at the very end of a reference and use
	 * "Lastname I." instead of the legacy "Lastname, I." author notation.  The
	 * year position is used below to select the parser without changing support
	 * for older exports.
	 */
	static Pattern sScopus_matchCurrentYear = Pattern.compile ("^(.*?)(?:,\\s*)?\\((\\d{4})\\)\\.?\\s*$");
	static Pattern sScopus_matchCurrentAuthor = Pattern.compile (
			"^([\\p{L}'\\u2019\\-]+(?:\\s+[\\p{L}'\\u2019\\-]+)*)\\s+([A-Z][A-Z.\\-]*\\.?)\\s*,\\s*(.*)$");
	static Pattern sScopus_matchCurrentPages = Pattern.compile (
			"^pp?\\.\\s*([A-Za-z]?[0-9]+)(?:[-\\u2013][A-Za-z]?[0-9]+)?\\.?$");
	static Pattern sScopus_matchLegacyPubAuthor = Pattern.compile (
			"(?:^|,\\s*)([^,]+),\\s*([A-Z][A-Z.\\-]*\\.?)");
	static Pattern sScopus_matchDOI = Pattern.compile (".*((DOI)|(doi))\\:?=?(10\\.[^/]+/ *[^;,]+).*");
	static Pattern sScopus_matchDOIURL = Pattern.compile (".*http://dx\\.doi\\.org/([^\\s,]+).*");

	
	private Map<String, Integer> attribute2Index = null;
	private CSVReader csv = null;
	
	private int debug_NCR = 0;
	
	@Override
	public void init(File file) throws IOException {
		attribute2Index = null;
		csv = null;
		super.init(file);
	}
		
	@Override
	protected void computeNextEntry () throws IOException {
		
		entry = null;
		
		if (csv==null) {
			csv = new CSVReader(br);
			String[] line = null;
			line = csv.readNext();
			if (line == null) return;
			String[] attributes = Arrays.stream(line).map(it ->  it.trim()).toArray(size -> new String[size]);
			if (attributes[0].startsWith("\uFEFF")) attributes[0] = attributes[0].substring(1);
			attribute2Index = IntStream.range(0, attributes.length).mapToObj (i -> Integer.valueOf(i)).collect(Collectors.toMap(i -> attributes[i].toUpperCase(), i -> i));
		}
		
		
		String[] line = null;
		line = csv.readNext();
		if (line == null) return;
		entry = parsePub(line);
	}
	
	
	@Override
	public void close() throws IOException {
		CRELogger.get().logDebug(String.format("Scopus NCR count=%d", debug_NCR));

		csv.close();
		super.close();
	}
	
	
	private PubType_MM parsePub (String[] line) {
		
		PubType_MM pub = new PubType_MM(); // .parseScopus(it, attributes, yearRange);
		
		pub.setPT("J"); // TODO: what is the default Publication Type? (No value in scopus!)

		// Current Scopus: "Lastname I.; ..."; legacy Scopus: "Lastname, I., ..."
		if ((attribute2Index.get("AUTHORS")!=null) && (line[attribute2Index.get("AUTHORS")]!=null)) {
			parsePublicationAuthors(line[attribute2Index.get("AUTHORS")], pub);
		}
		
		pub.getAU().forEach (e -> pub.addAF(e));		// there are no full names in Scopus 
		
		// Authors with affiliations: "<lastname>, <initials with dots>, affiliation"
		if ((attribute2Index.get("AUTHORS WITH AFFILIATIONS") != null) && (line[attribute2Index.get("AUTHORS WITH AFFILIATIONS")] != null)) {
		
			for (String author: line[attribute2Index.get("AUTHORS WITH AFFILIATIONS")].split("; ")) {
				String[] split = author.split(", ", 3);
				if (split.length == 3) {
					pub.addC1(new String[] { (split[0]+", "+split[1].replaceAll("\\.", "")), split[2] });
				}
				
				// if (author.contains("@")) System.out.println ("@@@");
			
				Matcher Scopus_matchEMail = sScopus_matchEMail.matcher(author);
				if (Scopus_matchEMail.find()) {
					// System.out.println (Scopus_matchEMail.group(1));
					pub.addEM(Scopus_matchEMail.group(1));
				}
			}
		}
			
		if ((attribute2Index.get("AFFILIATIONS") != null) && (line[attribute2Index.get("AFFILIATIONS")] != null)) {
			for (String aff: line[attribute2Index.get("AFFILIATIONS")].split("; ")) pub.addAA(aff);
		}
				
		pub.setTI(attribute2Index.get("TITLE") != null ? line[attribute2Index.get("TITLE")] : null);
		try { pub.setPY(Integer.valueOf(line[attribute2Index.get("YEAR")])); } catch (Exception e) { }

		pub.setSO(attribute2Index.get("SOURCE TITLE") != null ? line[attribute2Index.get("SOURCE TITLE")] : null);
		pub.setVL(attribute2Index.get("VOLUME") != null ? line[attribute2Index.get("VOLUME")] : null);
		pub.setIS(attribute2Index.get("ISSUE") != null ? line[attribute2Index.get("ISSUE")] : null);
		pub.setAR(attribute2Index.get("ART. NO.") != null ? line[attribute2Index.get("ART. NO.")] : null);
		
		try { pub.setBP(Integer.valueOf(line[attribute2Index.get("PAGE START")])); } catch (Exception e) { }
		try { pub.setEP(Integer.valueOf(line[attribute2Index.get("PAGE END")])); } catch (Exception e) { }
		try { pub.setPG(Integer.valueOf(line[attribute2Index.get("PAGE COUNT")])); } catch (Exception e) { }
		try { pub.setTC(Integer.valueOf(line[attribute2Index.get("CITED BY")])); } catch (Exception e) { }
		
		/* parse list of CRs */
		if ((attribute2Index.get("REFERENCES") != null) && (line[attribute2Index.get("REFERENCES")] != null)) {
			for (String crString: line[attribute2Index.get("REFERENCES")].split(";")) {
//				pub.addCR (parseCR (crString), true);
				
				CRType_MM cr = parseCR(crString);
				if (cr != null) {
					debug_NCR++;
					pub.addCR(cr, true);  
				}				
			}
		}
		
		pub.setDI(attribute2Index.get("DOI") != null ? line[attribute2Index.get("DOI")] : null);
		pub.setLI(attribute2Index.get("LINK") != null ? line[attribute2Index.get("LINK")] : null);
		pub.setAB(attribute2Index.get("ABSTRACT") != null ? line[attribute2Index.get("ABSTRACT")] : null);
		pub.setDE(attribute2Index.get("AUTHOR KEYWORDS") != null ? line[attribute2Index.get("AUTHOR KEYWORDS")] : null);
		pub.setDT(attribute2Index.get("DOCUMENT TYPE") != null ? line[attribute2Index.get("DOCUMENT TYPE")] : null);
		pub.setFS(attribute2Index.get("SOURCE") != null ? line[attribute2Index.get("SOURCE")] : null);
		
		// System.out.println(pub.getTI());
		pub.setUT(attribute2Index.get("EID") != null ? line[attribute2Index.get("EID")] : null);
		
		return pub;
	}

	private static void parsePublicationAuthors(String authors, PubType_MM pub) {
		if (authors.indexOf(';') >= 0 || authors.indexOf(',') < 0) {
			// Current exports separate authors with semicolons and omit the comma
			// between surname and initials. A single author has no separator.
			for (String author: authors.split(";\\s*")) {
				String name = author.trim().replaceAll("\\.$", "");
				int pos = name.lastIndexOf(' ');
				pub.addAU((pos > 0)
						? name.substring(0, pos) + "," + name.substring(pos + 1).replaceAll("\\.", "")
						: name);
			}
			return;
		}

		// Legacy exports use comma-separated "Lastname, I." pairs.
		Matcher authorMatcher = sScopus_matchLegacyPubAuthor.matcher(authors);
		while (authorMatcher.find()) {
			pub.addAU(authorMatcher.group(1).trim() + "," + authorMatcher.group(2).replaceAll("\\.", ""));
		}
	}
	
	protected static CRType_MM parseCR (String line) {
		
		line = line.trim();
		if (line.length() == 0) { 
			CRELogger.get().logDebug("Scopus import skipped an empty line");
			return null;
		}
		
		CRType_MM res = new CRType_MM();
		res.setFormatType (CRType.FORMATTYPE.SCOPUS);
		res.setCR(line);
		res.setJ_N("");
		res.setJ("");
		res.setTI("");

		if (isCurrentScopusReference(line)) {
			// Current format: authors and title first; year is the final field.
			parseCurrentCR(line, res);
		} else {
			// Legacy format: comma between surname/initials and year between title
			// and journal.  Keep the established parser for old exports.
			parseLegacyCR(line, res);
		}

		processJournalFields(res);
		return res;
	}

	private static boolean isCurrentScopusReference(String line) {
		return sScopus_matchCurrentYear.matcher(line).matches();
	}

	private static void parseLegacyCR(String line, CRType_MM res) {
		
		// parse all authors (but save first author only in AU_L, AU_F, AU; all authors go to AU_A)
		boolean firstAuthor = true;
		Matcher Scopus_matchAuthor = sScopus_matchAuthor.matcher(line);
		while (Scopus_matchAuthor.matches()) {
			if (firstAuthor) {
				res.setAU_L(Scopus_matchAuthor.group(1));
				res.setAU_F((Scopus_matchAuthor.group(2).trim()).substring(0,  1));
				res.setAU(Scopus_matchAuthor.group(1) + "," + Scopus_matchAuthor.group(2));
				res.setAU_A(Scopus_matchAuthor.group(1) + "," + Scopus_matchAuthor.group(2));
			} else {
				res.setAU_A(res.getAU_A() + "; " + Scopus_matchAuthor.group(1) + "," + Scopus_matchAuthor.group(2));
			}
			firstAuthor = false;
			line = Scopus_matchAuthor.group(3).trim();
			Scopus_matchAuthor.reset(line);
		}
		
		// find publication year and title
		Matcher Scopus_matchYearTitle = sScopus_matchYearTitle.matcher(line);
		if (Scopus_matchYearTitle.matches()) {
			if (Scopus_matchYearTitle.group(1).length() == 0) {
				try { res.setRPY(Integer.valueOf (Scopus_matchYearTitle.group(2))); } catch (NumberFormatException e) {}
				int pos = Scopus_matchYearTitle.group(3).indexOf(", ,");
				if (pos>=0) {
					res.setTI(Scopus_matchYearTitle.group(3).substring(0, pos));
					res.setJ_N("");
					res.setJ(Scopus_matchYearTitle.group(3).substring (pos+3).trim());
				} else {
					String[] crsplit = Scopus_matchYearTitle.group(3).split (",", 2);
					res.setJ_N(crsplit[0].trim());
					res.setJ(Scopus_matchYearTitle.group(3).trim());
				}
				
			} else {
				res.setTI(Scopus_matchYearTitle.group(1));
				try { res.setRPY(Integer.valueOf (Scopus_matchYearTitle.group(2))); } catch (NumberFormatException e) {}
				String[] crsplit = Scopus_matchYearTitle.group(3).split (",", 2);
				res.setJ_N(crsplit[0].trim());
				res.setJ(Scopus_matchYearTitle.group(3).trim());
			}
		} else {	// no year
			CRELogger.get().logDebug("Scopus import found no matching year");
			String[] crsplit = line.split (",", 2);
			res.setJ_N(crsplit[0].trim());
			res.setJ(line.trim());
			CRELogger.get().logDebug("Scopus journal mapping: " + line + " -> " + res.getJ_N() + "/" + res.getJ());
		}
	}

	private static void parseCurrentCR(String line, CRType_MM res) {
		Matcher yearMatcher = sScopus_matchCurrentYear.matcher(line);
		if (!yearMatcher.matches()) return;

		line = yearMatcher.group(1).trim();
		try { res.setRPY(Integer.valueOf(yearMatcher.group(2))); } catch (NumberFormatException e) {}

		// Consume the unambiguous "Lastname Initials," prefix from the left.
		boolean firstAuthor = true;
		Matcher authorMatcher = sScopus_matchCurrentAuthor.matcher(line);
		while (authorMatcher.matches()) {
			String lastName = authorMatcher.group(1).trim();
			String initials = authorMatcher.group(2).trim();
			String author = lastName + "," + initials;

			if (firstAuthor) {
				res.setAU_L(lastName);
				res.setAU_F(initials.substring(0, 1));
				res.setAU(author);
				res.setAU_A(author);
				firstAuthor = false;
			} else {
				res.setAU_A(res.getAU_A() + "; " + author);
			}

			line = authorMatcher.group(3).trim();
			if (line.matches("^Et al\\.,.*")) {
				line = line.replaceFirst("^Et al\\.,\\s*", "");
				break;
			}
			authorMatcher.reset(line);
		}

		List<String> parts = Arrays.stream(line.split("\\s*,\\s*"))
				.map(String::trim)
				.collect(Collectors.toCollection(ArrayList::new));
		if (parts.isEmpty()) return;

		// Current Scopus fields are ordered as source, volume, issue, pages.
		// Remove these fields from the right so commas inside a title remain in TI.
		Matcher pageMatcher = sScopus_matchCurrentPages.matcher(parts.get(parts.size() - 1));
		if (pageMatcher.matches()) {
			res.setPAG(pageMatcher.group(1));
			parts.remove(parts.size() - 1);
		}

		List<String> numericFields = new ArrayList<>();
		while (!parts.isEmpty() && parts.get(parts.size() - 1).matches("[0-9]+")) {
			numericFields.add(0, parts.remove(parts.size() - 1));
		}
		if (!numericFields.isEmpty()) res.setVOL(numericFields.get(0));

		if (parts.isEmpty()) return;
		String journal = parts.remove(parts.size() - 1);
		res.setJ_N(journal);

		List<String> journalFields = Arrays.stream(line.split("\\s*,\\s*"))
				.map(String::trim)
				.collect(Collectors.toList());
		int journalIndex = parts.size();
		res.setJ(String.join(", ", journalFields.subList(Math.max(0, journalIndex), journalFields.size())));
		res.setTI(String.join(", ", parts));
	}

	private static void processJournalFields(CRType_MM res) {


		// check if year available and in the given year range
//		if (res.RPY == null) return null;
		
//		if (res.getRPY() != null) {
//			if (((res.getRPY() < yearRange[0]) && (yearRange[0]>0)) || ((res.getRPY() > yearRange[1]) && (yearRange[1]>0))) return null;
//		} else {
//			if ((yearRange[0]>0) || (yearRange[1]>0)) return null;
//		}

		
		// process Journal names
		String[] split = res.getJ_N().split(" ");
		res.setJ_S((split.length==1) ? split[0] : Arrays.stream (split).reduce("",  (x,y) -> x + ((y.length()>0) ? y.substring(0,1) : "") ));

		
		Matcher Scopus_matchDOI = sScopus_matchDOI.matcher (res.getCR().replaceAll(" ",""));
		if (Scopus_matchDOI.matches()) {
			res.setDOI(Scopus_matchDOI.group(4));
		}
		
		Matcher Scopus_matchDOIURL = sScopus_matchDOIURL.matcher (res.getCR());
		if (Scopus_matchDOIURL.matches()) {
			res.setDOI(Scopus_matchDOIURL.group(1));
		}

		if ((res.getJ().toLowerCase().indexOf("doi")>=0) && (res.getDOI() == null)) {
			// TODO: J8 improve DOI identification
			CRELogger.get().logDebug("DOI could not be identified in journal=" + res.getJ());
		}
		
		
		// Only legacy references encode volume as "17 (4)".  Current references
		// were parsed positionally above; scanning their separate volume and issue
		// numbers here would incorrectly overwrite the volume with the issue.
		if (!isCurrentScopusReference(res.getCR())) {
			for (String it: res.getJ().split (",")) {
				String s = it.trim();
				for (Pattern p: sScopus_matchPAG) {
					Matcher matchP = p.matcher(s.trim());
					if (matchP.matches()) res.setPAG(matchP.group(1));
				}

				for (Pattern p: sScopus_matchVOL) {
					Matcher matchV = p.matcher(s.trim());
					if (matchV.matches()) res.setVOL(matchV.group(1));
				}
			}
		}
		
	}
	
} 

