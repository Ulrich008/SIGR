package com.example.SIGR.services;

import com.example.SIGR.exception.NpiExistantException;

import com.example.SIGR.entity.TypeEvenementSecurite;

import com.example.SIGR.dto.request.AgentRequest;
import com.example.SIGR.dto.response.AgentResponse;
import com.example.SIGR.dto.response.ImportLigneErreurResponse;
import com.example.SIGR.dto.response.ImportResultResponse;
import com.example.SIGR.entity.Agent;
import com.example.SIGR.entity.Ministere;
import com.example.SIGR.entity.Profil;
import com.example.SIGR.entity.Role;
import com.example.SIGR.entity.Sexe;
import com.example.SIGR.entity.UniteAdministrative;
import com.example.SIGR.config.MinistereInterceptor;
import com.example.SIGR.repository.AgentRepository;
import com.example.SIGR.repository.MinistereRepository;
import com.example.SIGR.repository.NotificationRepository;
import com.example.SIGR.repository.ProfilRepository;
import com.example.SIGR.repository.UniteAdministrativeRepository;
import com.example.SIGR.security.SecurityUtils;
import com.example.SIGR.util.ExcelImportUtils;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.hibernate.Session;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.Rectangle;
import java.awt.Color;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AgentServiceImpl implements AgentService {

    private final AgentRepository agentRepository;
    private final UniteAdministrativeRepository uniteRepository;
    private final ProfilRepository profilRepository;
    private final MinistereRepository ministereRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final JournalSecuriteService journal;

    @PersistenceContext
    private EntityManager entityManager;

    public AgentServiceImpl(
            AgentRepository agentRepository,
            UniteAdministrativeRepository uniteRepository,
            ProfilRepository profilRepository,
            MinistereRepository ministereRepository,
            NotificationRepository notificationRepository,
            PasswordEncoder passwordEncoder,
            Validator validator,
            JournalSecuriteService journal
    ) {
        this.journal = journal;
        this.agentRepository = agentRepository;
        this.uniteRepository = uniteRepository;
        this.profilRepository = profilRepository;
        this.ministereRepository = ministereRepository;
        this.notificationRepository = notificationRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    @Override
    @Transactional
    public AgentResponse create(AgentRequest request) {

        // ================= PASSWORD =================

        if (request.getPassword() == null
                || request.getPassword().isBlank()) {

            throw new RuntimeException(
                    "Le mot de passe est obligatoire"
            );
        }

        // ================= RÔLE =================

        verifierAttributionRole(request.getRole());

        // ================= UNITE =================
        // Obligatoire uniquement pour un AGENT (profil métier travaillant
        // dans une unité précise). Un ADMIN gère l'ensemble de son
        // ministère (il crée lui-même ses UA après coup) et un SUPER_ADMIN
        // a un accès global : ni l'un ni l'autre n'est rattaché de force
        // à une unité dès sa création.

        boolean uniteFournie = request.getCodeUnite() != null && !request.getCodeUnite().isBlank();

        if (request.getRole() == Role.AGENT && !uniteFournie) {
            throw new RuntimeException("Le code de l'unité est obligatoire");
        }

        UniteAdministrative unite = null;
        if (uniteFournie) {
            unite = uniteRepository
                    .findByCode(request.getCodeUnite())
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Unité introuvable : "
                                            + request.getCodeUnite()
                            )
                    );
        }

        // ================= PROFIL =================

        Profil profil = resoudreProfil(request.getRole(), request.getCodeProfil());

        // ================= MINISTERE =================

        String codeMinistereCible = resoudreCodeMinistereCible(
                request.getCodeMinistere()
        );

        Ministere ministere = null;
        if (codeMinistereCible != null) {
            ministere = ministereRepository
                    .findByCode(codeMinistereCible)
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Ministère introuvable : "
                                            + codeMinistereCible
                            )
                    );
        }

        // ================= PERSONNE DÉJÀ CONNUE (NPI ou nom + prénoms) =================
        // Même ministère : refus. Autre ministère : l'utilisateur choisit de
        // cumuler (deux affectations, deux UA différentes) ou de mettre fin
        // à l'ancienne affectation avant la création.

        List<String> comptesAFermer = traiterPersonneExistante(request, ministere, unite);

        // ================= GENERATION MATRICULE =================

        String matricule = genererMatricule(profil, unite, ministere);

        // ================= CREATION =================

        Agent agent = new Agent();

        agent.setMatricule(matricule);

        agent.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        agent.setEnabled(true);

        agent.setNpi(request.getNpi());
        agent.setNom(request.getNom());
        agent.setPrenoms(request.getPrenoms());
        agent.setSexe(request.getSexe());
        agent.setRole(request.getRole());
        agent.setDateNaissance(request.getDateNaissance());
        agent.setDatePriseService(request.getDatePriseService());
        agent.setEmail(request.getEmail());

        agent.setUnite(unite);

        // ================= PROFIL =================

        agent.setProfil(profil);

        // ================= MINISTERE =================

        agent.setMinistere(ministere);

        Agent saved = agentRepository.save(agent);

        journal.enregistrer(TypeEvenementSecurite.COMPTE_CREE, saved.getMatricule(),
                "Compte créé : " + habilitations(saved));

        for (String ancien : comptesAFermer) {
            String motif = "Fin d'affectation : agent affecté au ministère "
                    + (ministere != null ? ministere.getNom() : "") + " (nouveau matricule " + saved.getMatricule() + ")";
            agentRepository.revoquerSansFiltre(ancien, motif);
            journal.enregistrer(TypeEvenementSecurite.COMPTE_REVOQUE, ancien, motif);
        }

        return toResponse(saved);
    }

    @Override
    public AgentResponse getByMatricule(String matricule) {

        Agent agent = agentRepository
                .findByMatricule(matricule)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Agent introuvable : " + matricule
                        )
                );

        // DGI : la consultation de la fiche d'un autre agent est tracée
        if (!matricule.equals(SecurityUtils.getCurrentUser())) {
            journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_CONSULTEES, matricule,
                    "Consultation de la fiche de l'agent");
        }

        return toResponse(agent);
    }

    @Override
    public Agent getAgentEntityByMatricule(String matricule) {
        return agentRepository
                .findByMatricule(matricule)
                .orElse(null);
    }

    /**
     * Un agent doit toujours pouvoir se retrouver lui-même : cette
     * méthode désactive temporairement le filtre par ministère (qui
     * pourrait sinon, selon le contexte, l'exclure de sa propre
     * recherche) le temps de la requête, puis le restaure à
     * l'identique pour ne pas affecter la suite du traitement.
     */
    @Override
    public AgentResponse getMe(String matricule) {
        return toResponse(trouverAgentCourantSansFiltre(matricule));
    }

    @Override
    public void changerMotDePasse(String matricule, String ancienMotDePasse, String nouveauMotDePasse) {

        Agent agent = trouverAgentCourantSansFiltre(matricule);

        if (!passwordEncoder.matches(ancienMotDePasse, agent.getPassword())) {
            throw new RuntimeException("Mot de passe actuel incorrect");
        }

        agent.setPassword(passwordEncoder.encode(nouveauMotDePasse));
        agentRepository.save(agent);
        journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_MODIFIEES, matricule,
                "Mot de passe changé par l'agent");
    }

    @Override
    public AgentResponse modifierMonEmail(String matricule, String email) {

        Agent agent = trouverAgentCourantSansFiltre(matricule);
        agent.setEmail(email != null && !email.isBlank() ? email : null);
        journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_MODIFIEES, matricule, "Email modifié par l'agent");

        return toResponse(agentRepository.save(agent));
    }

    /**
     * Recherche un agent par son propre matricule en désactivant
     * temporairement le filtre par ministère : un agent doit toujours
     * pouvoir se retrouver lui-même, quel que soit l'état du filtre pour
     * la requête en cours (self-service : getMe, changement de mot de
     * passe, modification d'email).
     */
    private Agent trouverAgentCourantSansFiltre(String matricule) {

        Session session = entityManager.unwrap(Session.class);
        boolean filtreActif = session.getEnabledFilter("ministereFilter") != null;

        if (filtreActif) {
            session.disableFilter("ministereFilter");
        }

        try {
            return agentRepository
                    .findByMatricule(matricule)
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Agent introuvable : " + matricule
                            )
                    );

        } finally {
            if (filtreActif) {
                String codeMinistere = SecurityUtils.getCurrentMinistereCode();
                session.enableFilter("ministereFilter")
                        .setParameter(
                                "codeMinistere",
                                codeMinistere != null
                                        ? codeMinistere
                                        : MinistereInterceptor.AUCUN_MINISTERE
                        );
            }
        }
    }

    @Override
    public List<AgentResponse> getAll() {

        List<Agent> agents = agentRepository.findAll();

        // Un AGENT (profil métier) ne doit voir que les agents de sa propre
        // unité administrative, pas tout son ministère (déjà restreint par
        // le filtre Hibernate pour ADMIN/SUPER_ADMIN, mais un AGENT a besoin
        // d'un périmètre plus étroit — typiquement pour choisir un
        // responsable dans un formulaire sans exposer tout le ministère).
        if (SecurityUtils.hasAuthority("AGENT")) {

            String matricule = SecurityUtils.getCurrentUser();
            String codeUniteCourant = matricule != null
                    ? agentRepository.findCodeUniteByMatricule(matricule)
                    : null;

            agents = agents.stream()
                    .filter(a -> codeUniteCourant != null
                            && a.getUnite() != null
                            && codeUniteCourant.equals(a.getUnite().getCode()))
                    .collect(Collectors.toList());

            // DGI : un agent n'a pas à voir les données personnelles de ses
            // collègues (NPI, date de naissance, email) : seule l'identité
            // utile au choix d'un responsable est renvoyée.
            return agents.stream()
                    .map(this::toResponseRestreinte)
                    .collect(Collectors.toList());
        }

        return agents.stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ================= EXPORT PDF =================

    private static final Color VERT_ENTETE   = new Color(4, 120, 87);   // emerald-700
    private static final Color VERT_CLAIR    = new Color(209, 250, 229); // emerald-100
    private static final Color GRIS_ZEBRA    = new Color(248, 250, 252); // slate-50
    private static final Color GRIS_TEXTE    = new Color(71, 85, 105);   // slate-600
    private static final Color ROUGE_INACTIF = new Color(190, 18, 60);   // rose-700

    @Override
    public byte[] generateAgentsPdf(String codeMinistereDemande) {

        boolean superAdmin = SecurityUtils.hasAuthority("SUPER_ADMIN");

        journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_EXPORTEES, SecurityUtils.getCurrentUser(),
                "Export PDF de la liste des agents" + (codeMinistereDemande != null ? " (ministère " + codeMinistereDemande + ")" : ""));

        String codeMinistereEffectif;
        List<Agent> agents;

        if (superAdmin) {
            if (codeMinistereDemande == null || codeMinistereDemande.isBlank()) {
                throw new RuntimeException(
                        "Le code du ministère est obligatoire pour un super-administrateur"
                );
            }
            codeMinistereEffectif = codeMinistereDemande;

            // Le SUPER_ADMIN n'est pas soumis au filtre par ministère :
            // agentRepository.findAll() renvoie tous les agents, il faut
            // donc filtrer nous-mêmes sur le ministère demandé.
            agents = agentRepository.findAll().stream()
                    .filter(a -> a.getMinistere() != null
                            && codeMinistereEffectif.equals(a.getMinistere().getCode()))
                    .collect(Collectors.toList());
        } else {
            // ADMIN : déjà cantonné à son propre ministère par le filtre
            // Hibernate, peu importe ce qui est demandé en paramètre.
            codeMinistereEffectif = SecurityUtils.getCurrentMinistereCode();
            agents = agentRepository.findAll();
        }

        Ministere ministere = ministereRepository.findByCode(codeMinistereEffectif)
                .orElseThrow(() -> new RuntimeException(
                        "Ministère introuvable : " + codeMinistereEffectif
                ));

        agents.sort(Comparator.comparing(
                a -> a.getNom() != null ? a.getNom() : "",
                String.CASE_INSENSITIVE_ORDER
        ));

        return construirePdfAgents(ministere, agents);
    }

    private byte[] construirePdfAgents(Ministere ministere, List<Agent> agents) {

        Document document = new Document(PageSize.A4.rotate(), 30, 30, 90, 50);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new EnteteEtPiedDePage(ministere));

            document.open();

            Font titreFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.WHITE);
            Font sousTitreFont = FontFactory.getFont(FontFactory.HELVETICA, 11, VERT_CLAIR);
            Font infoFont = FontFactory.getFont(FontFactory.HELVETICA, 9, GRIS_TEXTE);

            Paragraph espace = new Paragraph(" ");
            espace.setSpacingAfter(4f);
            document.add(espace);

            Paragraph infos = new Paragraph();
            infos.add(new Chunk(
                    "Ministère : " + ministere.getNom() + " (" + ministere.getCode() + ")\n",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, GRIS_TEXTE)
            ));
            infos.add(new Chunk(
                    agents.size() + " agent(s) — généré le "
                            + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                    infoFont
            ));
            infos.setSpacingAfter(14f);
            document.add(infos);

            if (agents.isEmpty()) {
                Paragraph aucunAgent = new Paragraph(
                        "Aucun agent n'a encore été créé pour ce ministère.",
                        FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 11, GRIS_TEXTE)
                );
                document.add(aucunAgent);
            } else {
                document.add(construireTableauAgents(agents));
            }

            document.close();

            return out.toByteArray();

        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de la génération du PDF des agents", e);
        }
    }

    private PdfPTable construireTableauAgents(List<Agent> agents) throws Exception {

        String[] entetes = {
                "Matricule", "Nom", "Prénoms", "Sexe", "Rôle",
                "Profil", "Unité", "Statut", "Prise de service"
        };
        float[] largeurs = { 10f, 14f, 16f, 7f, 10f, 14f, 15f, 8f, 12f };

        PdfPTable table = new PdfPTable(entetes.length);
        table.setWidthPercentage(100);
        table.setWidths(largeurs);
        table.setHeaderRows(1);

        Font enteteFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
        for (String entete : entetes) {
            PdfPCell cell = new PdfPCell(new Phrase(entete, enteteFont));
            cell.setBackgroundColor(VERT_ENTETE);
            cell.setPadding(6f);
            cell.setBorderColor(VERT_ENTETE);
            cell.setHorizontalAlignment(Element.ALIGN_LEFT);
            table.addCell(cell);
        }

        Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY);
        Font actifFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, VERT_ENTETE);
        Font inactifFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, ROUGE_INACTIF);

        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        boolean zebre = false;

        for (Agent agent : agents) {

            Color fond = zebre ? GRIS_ZEBRA : Color.WHITE;
            zebre = !zebre;

            ajouterCellule(table, agent.getMatricule(), cellFont, fond);
            ajouterCellule(table, agent.getNom(), cellFont, fond);
            ajouterCellule(table, agent.getPrenoms(), cellFont, fond);
            ajouterCellule(table, agent.getSexe() != null ? agent.getSexe().name() : "-", cellFont, fond);
            ajouterCellule(table, agent.getRole() != null ? agent.getRole().name() : "-", cellFont, fond);
            ajouterCellule(table, agent.getProfil() != null ? agent.getProfil().getLibelle() : "-", cellFont, fond);
            ajouterCellule(table, agent.getUnite() != null ? agent.getUnite().getLibelle() : "-", cellFont, fond);

            boolean actif = Boolean.TRUE.equals(agent.getEnabled());
            PdfPCell statutCell = new PdfPCell(new Phrase(
                    actif ? "Actif" : "Inactif",
                    actif ? actifFont : inactifFont
            ));
            statutCell.setBackgroundColor(fond);
            statutCell.setPadding(5f);
            statutCell.setBorderColor(Color.LIGHT_GRAY);
            table.addCell(statutCell);

            String datePriseService = agent.getDatePriseService() != null
                    ? agent.getDatePriseService().format(dateFormat)
                    : "-";
            ajouterCellule(table, datePriseService, cellFont, fond);
        }

        return table;
    }

    private void ajouterCellule(PdfPTable table, String valeur, Font font, Color fond) {
        PdfPCell cell = new PdfPCell(new Phrase(valeur != null ? valeur : "-", font));
        cell.setBackgroundColor(fond);
        cell.setPadding(5f);
        cell.setBorderColor(Color.LIGHT_GRAY);
        table.addCell(cell);
    }

    /**
     * Bandeau vert en en-tête de chaque page + pied de page avec
     * pagination, pour un rendu plus soigné qu'un simple tableau brut.
     */
    private static class EnteteEtPiedDePage extends PdfPageEventHelper {

        private final Ministere ministere;

        EnteteEtPiedDePage(Ministere ministere) {
            this.ministere = ministere;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {

            com.lowagie.text.pdf.PdfContentByte canvas = writer.getDirectContent();

            // Bandeau d'en-tête
            Rectangle pageSize = document.getPageSize();
            canvas.saveState();
            canvas.setColorFill(VERT_ENTETE);
            canvas.rectangle(0, pageSize.getHeight() - 60, pageSize.getWidth(), 60);
            canvas.fill();
            canvas.restoreState();

            com.lowagie.text.pdf.ColumnText.showTextAligned(
                    canvas,
                    Element.ALIGN_LEFT,
                    new Phrase("Liste des agents — " + ministere.getNom(),
                            FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.WHITE)),
                    36, pageSize.getHeight() - 38, 0
            );

            com.lowagie.text.pdf.ColumnText.showTextAligned(
                    canvas,
                    Element.ALIGN_RIGHT,
                    new Phrase("SIGR", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, VERT_CLAIR)),
                    pageSize.getWidth() - 36, pageSize.getHeight() - 38, 0
            );

            // Pied de page
            canvas.saveState();
            canvas.setLineWidth(0.5f);
            canvas.setColorStroke(Color.LIGHT_GRAY);
            canvas.moveTo(36, 40);
            canvas.lineTo(pageSize.getWidth() - 36, 40);
            canvas.stroke();
            canvas.restoreState();

            com.lowagie.text.pdf.ColumnText.showTextAligned(
                    canvas,
                    Element.ALIGN_LEFT,
                    new Phrase("Système Intégré de Gestion des Risques (SIGR)",
                            FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY)),
                    36, 26, 0
            );

            com.lowagie.text.pdf.ColumnText.showTextAligned(
                    canvas,
                    Element.ALIGN_RIGHT,
                    new Phrase("Page " + document.getPageNumber(),
                            FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY)),
                    pageSize.getWidth() - 36, 26, 0
            );
        }
    }

    /**
     * Personne déjà connue — même NPI OU mêmes nom + prénoms (casse, accents,
     * espaces ignorés) — sur un compte non révoqué :
     *  - dans le ministère cible → refus (l'agent y existe déjà) ;
     *  - dans un autre ministère, sans choix → NpiExistantException (409) pour
     *    que l'interface demande « cumuler » ou « mettre fin » ;
     *  - CUMULER → autorisé si l'UA cible diffère de toutes les UA actuelles ;
     *  - METTRE_FIN → renvoie les matricules à révoquer après la création.
     */
    private List<String> traiterPersonneExistante(AgentRequest request, Ministere ministere, UniteAdministrative unite) {
        boolean npiFourni = request.getNpi() != null && !request.getNpi().isBlank();
        boolean nomFourni = request.getNom() != null && !request.getNom().isBlank()
                && request.getPrenoms() != null && !request.getPrenoms().isBlank();

        // matricule -> [ligne, motif]
        Map<String, Object[]> trouves = new java.util.LinkedHashMap<>();
        if (npiFourni) {
            for (Object[] l : agentRepository.findAffectationsActivesParNpi(request.getNpi())) {
                trouves.put((String) l[0], new Object[]{l, "NPI"});
            }
        }
        if (nomFourni) {
            for (Object[] l : agentRepository.findAffectationsActivesParNomPrenoms(request.getNom(), request.getPrenoms())) {
                trouves.merge((String) l[0], new Object[]{l, "NOM"},
                        (deja, nouveau) -> new Object[]{deja[0], "NPI_ET_NOM"});
            }
        }
        if (trouves.isEmpty()) return List.of();

        String personne = (request.getNom() == null ? "" : request.getNom().trim()) + " "
                + (request.getPrenoms() == null ? "" : request.getPrenoms().trim());
        String codeMinistereCible = ministere != null ? ministere.getCode() : null;
        List<Map<String, String>> affectations = new ArrayList<>();
        for (Object[] t : trouves.values()) {
            Object[] l = (Object[]) t[0];
            String motif = (String) t[1];
            String matricule = (String) l[0];
            String codeMin = (String) l[1];
            String nomMin = (String) l[2];
            String npiExistant = (String) l[5];
            if (java.util.Objects.equals(codeMin, codeMinistereCible)) {
                String critere = "NOM".equals(motif)
                        ? "Un agent nommé " + personne.trim()
                        : "Cet agent (NPI " + request.getNpi() + ")";
                throw new RuntimeException(critere + " existe déjà dans ce ministère"
                        + (nomMin != null ? " (" + nomMin + ")" : "") + " sous le matricule " + matricule
                        + (npiExistant != null && !"NPI".equals(motif) ? ", NPI " + npiExistant : "") + ".");
            }
            Map<String, String> a = new java.util.LinkedHashMap<>();
            a.put("matricule", matricule);
            a.put("codeMinistere", codeMin);
            a.put("ministere", nomMin != null ? nomMin : codeMin);
            a.put("codeUnite", (String) l[3]);
            a.put("unite", (String) l[4]);
            a.put("npi", npiExistant);
            a.put("motif", motif);
            affectations.add(a);
        }

        String choix = request.getChoixNpiExistant() == null ? "" : request.getChoixNpiExistant().trim().toUpperCase();
        switch (choix) {
            case "CUMULER" -> {
                if (unite != null) {
                    for (Map<String, String> a : affectations) {
                        if (unite.getCode().equals(a.get("codeUnite"))) {
                            throw new RuntimeException("Cumul impossible : l'agent est déjà affecté à l'unité "
                                    + a.get("unite") + ". Choisissez une autre unité administrative.");
                        }
                    }
                }
                return List.of();
            }
            case "METTRE_FIN" -> {
                return affectations.stream().map(a -> a.get("matricule")).toList();
            }
            default -> {
                String ou = affectations.stream()
                        .map(a -> a.get("ministere") + (a.get("unite") != null ? " — " + a.get("unite") : "")
                                + " (matricule " + a.get("matricule") + ")")
                        .collect(java.util.stream.Collectors.joining(" ; "));
                boolean parNomSeulement = affectations.stream().allMatch(a -> "NOM".equals(a.get("motif")));
                throw new NpiExistantException("Cette personne ("
                        + (parNomSeulement ? personne.trim() : "NPI " + request.getNpi())
                        + ") existe déjà : " + ou + ". Voulez-vous cumuler les affectations "
                        + "ou mettre fin à l'ancienne avant de la créer ici ?", affectations);
            }
        }
    }

    /**
     * Interdit deux agents portant les mêmes nom ET prénoms (casse, accents et espaces ignorés).
     */
    private void verifierHomonyme(String nom, String prenoms, String matriculeExclu, String npi) {
        if (nom == null || nom.isBlank() || prenoms == null || prenoms.isBlank()) return;
        if (agentRepository.existsHomonyme(nom, prenoms,
                matriculeExclu == null ? "" : matriculeExclu, npi == null ? "" : npi)) {
            throw new RuntimeException(
                    "Un agent nommé " + nom.trim() + " " + prenoms.trim()
                            + " existe déjà. Vérifiez qu'il ne s'agit pas de la même personne."
            );
        }
    }

    @Override
    public AgentResponse update(String matricule, AgentRequest request) {

        Agent agent = agentRepository
                .findByMatricule(matricule)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Agent introuvable : " + matricule
                        )
                );

        // DGI : état avant modification, pour tracer chaque changement
        String roleAvant = agent.getRole() != null ? agent.getRole().name() : null;
        String profilAvant = agent.getProfil() != null ? agent.getProfil().getCode() : null;
        String uniteAvant = agent.getUnite() != null ? agent.getUnite().getCode() : null;
        String ministereAvant = agent.getMinistere() != null ? agent.getMinistere().getCode() : null;
        String persoAvant = donneesPersonnelles(agent);
        boolean motDePasseChange = request.getPassword() != null && !request.getPassword().isBlank();

        // ================= NPI =================

        if (request.getNpi() != null
                && !request.getNpi().isBlank()) {

            // Seul un CHANGEMENT de NPI est contrôlé : un agent en cumul partage
            // légitimement son NPI avec son compte de l'autre ministère.
            boolean npiChange = agent.getNpi() == null
                    || !agent.getNpi().replace(" ", "").equalsIgnoreCase(request.getNpi().replace(" ", ""));

            if (npiChange && agentRepository.existsNpiAutreAgent(request.getNpi(), agent.getMatricule())) {

                throw new RuntimeException(
                        "Ce NPI est déjà utilisé par un autre agent : "
                                + request.getNpi()
                                + ". Pour affecter cette personne à un autre ministère, passez par la création d'agent."
                );
            }

            agent.setNpi(request.getNpi());
        }

        // ================= PASSWORD =================

        if (request.getPassword() != null
                && !request.getPassword().isBlank()) {

            agent.setPassword(
                    passwordEncoder.encode(
                            request.getPassword()
                    )
            );
        }

        // ================= AUTRES CHAMPS =================

        verifierHomonyme(
                request.getNom() != null && !request.getNom().isBlank() ? request.getNom() : agent.getNom(),
                request.getPrenoms() != null && !request.getPrenoms().isBlank() ? request.getPrenoms() : agent.getPrenoms(),
                agent.getMatricule(),
                request.getNpi() != null && !request.getNpi().isBlank() ? request.getNpi() : agent.getNpi()
        );

        if (request.getNom() != null
                && !request.getNom().isBlank()) {

            agent.setNom(request.getNom());
        }

        if (request.getPrenoms() != null
                && !request.getPrenoms().isBlank()) {

            agent.setPrenoms(request.getPrenoms());
        }

        if (request.getSexe() != null) {
            agent.setSexe(request.getSexe());
        }

        if (request.getRole() != null) {
            verifierAttributionRole(request.getRole());
            agent.setRole(request.getRole());
        }

        if (request.getDateNaissance() != null) {
            agent.setDateNaissance(
                    request.getDateNaissance()
            );
        }

        if (request.getDatePriseService() != null) {
            agent.setDatePriseService(
                    request.getDatePriseService()
            );
        }

        if (request.getEmail() != null) {
            // Chaîne vide autorisée : permet de retirer un email déjà saisi.
            agent.setEmail(request.getEmail().isBlank() ? null : request.getEmail());
        }

        // ================= UNITE =================

        if (request.getCodeUnite() != null
                && !request.getCodeUnite().isBlank()) {

            UniteAdministrative unite = uniteRepository
                    .findByCode(request.getCodeUnite())
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Unité introuvable : "
                                            + request.getCodeUnite()
                            )
                    );

            agent.setUnite(unite);
        }

        // ================= PROFIL =================

        if (request.getCodeProfil() != null
                && !request.getCodeProfil().isBlank()) {

            Profil profil = profilRepository
                    .findByCode(request.getCodeProfil())
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Profil introuvable : "
                                            + request.getCodeProfil()
                            )
                    );

            agent.setProfil(profil);

        } else if (agent.getRole() != Role.AGENT) {

            // Un ADMIN/SUPER_ADMIN n'a pas de profil métier : si le
            // formulaire n'en fournit aucun, on retire explicitement
            // l'ancien profil au lieu de le laisser traîner en base
            // (sinon un agent devenu ADMIN garderait silencieusement
            // son ancien profil, invisible et incohérent).
            agent.setProfil(null);
        }

        // Un AGENT doit obligatoirement avoir un profil métier
        // (ADMIN/SUPER_ADMIN n'en ont pas besoin, leur accès vient du rôle)
        if (agent.getRole() == Role.AGENT && agent.getProfil() == null) {
            throw new RuntimeException(
                    "Le profil métier est obligatoire pour un agent"
            );
        }

        // ================= MINISTERE =================

        if (request.getCodeMinistere() != null
                && !request.getCodeMinistere().isBlank()) {

            String codeMinistereCible = resoudreCodeMinistereCible(
                    request.getCodeMinistere()
            );

            Ministere ministere = ministereRepository
                    .findByCode(codeMinistereCible)
                    .orElseThrow(() ->
                            new RuntimeException(
                                    "Ministère introuvable : "
                                            + codeMinistereCible
                            )
                    );

            agent.setMinistere(ministere);
        }

        Agent updated = agentRepository.save(agent);

        tracerChangement(TypeEvenementSecurite.ROLE_MODIFIE, matricule, "Rôle", roleAvant,
                updated.getRole() != null ? updated.getRole().name() : null);
        tracerChangement(TypeEvenementSecurite.PROFIL_MODIFIE, matricule, "Profil", profilAvant,
                updated.getProfil() != null ? updated.getProfil().getCode() : null);
        tracerChangement(TypeEvenementSecurite.UNITE_MODIFIEE, matricule, "Unité administrative", uniteAvant,
                updated.getUnite() != null ? updated.getUnite().getCode() : null);
        tracerChangement(TypeEvenementSecurite.MINISTERE_MODIFIE, matricule, "Ministère", ministereAvant,
                updated.getMinistere() != null ? updated.getMinistere().getCode() : null);
        if (motDePasseChange) {
            journal.enregistrer(TypeEvenementSecurite.MOT_DE_PASSE_REINITIALISE, matricule,
                    "Mot de passe réinitialisé par l'administrateur");
        }
        String persoApres = donneesPersonnelles(updated);
        if (!persoApres.equals(persoAvant)) {
            journal.enregistrer(TypeEvenementSecurite.DONNEES_PERSONNELLES_MODIFIEES, matricule,
                    "Champs modifiés : " + champsModifies(persoAvant, persoApres));
        }

        return toResponse(updated);
    }

    // ================= DGI : TRAÇABILITÉ =================

    private void tracerChangement(TypeEvenementSecurite type, String matricule, String libelle,
                                  String avant, String apres) {
        if (!java.util.Objects.equals(avant, apres)) {
            journal.enregistrer(type, matricule,
                    libelle + " : " + (avant != null ? avant : "aucun") + " → " + (apres != null ? apres : "aucun"));
        }
    }

    private static final String[] CHAMPS_PERSONNELS =
            {"NPI", "Nom", "Prénoms", "Sexe", "Date de naissance", "Date de prise de service", "Email"};

    /** Empreinte des données personnelles (valeurs jamais écrites dans le journal) */
    private static String donneesPersonnelles(Agent a) {
        return String.join("\u0001",
                String.valueOf(a.getNpi()), String.valueOf(a.getNom()), String.valueOf(a.getPrenoms()),
                String.valueOf(a.getSexe()), String.valueOf(a.getDateNaissance()),
                String.valueOf(a.getDatePriseService()), String.valueOf(a.getEmail()));
    }

    private static String champsModifies(String avant, String apres) {
        String[] a = avant.split("\u0001", -1);
        String[] b = apres.split("\u0001", -1);
        List<String> champs = new java.util.ArrayList<>();
        for (int i = 0; i < CHAMPS_PERSONNELS.length && i < a.length && i < b.length; i++) {
            if (!a[i].equals(b[i])) champs.add(CHAMPS_PERSONNELS[i]);
        }
        return String.join(", ", champs);
    }

    private static String habilitations(Agent a) {
        return "rôle " + (a.getRole() != null ? a.getRole().name() : "aucun")
                + ", profil " + (a.getProfil() != null ? a.getProfil().getCode() : "aucun")
                + ", unité " + (a.getUnite() != null ? a.getUnite().getCode() : "aucune")
                + ", ministère " + (a.getMinistere() != null ? a.getMinistere().getCode() : "aucun");
    }

    @Override
    public AgentResponse changeStatus(
            String matricule,
            Boolean enabled
    ) {
        return changeStatus(matricule, enabled, null);
    }

    @Override
    public AgentResponse changeStatus(
            String matricule,
            Boolean enabled,
            String motif
    ) {

        Agent agent = agentRepository
                .findByMatricule(matricule)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Agent introuvable : "
                                        + matricule
                        )
                );

        if (agent.isRevoque() && Boolean.TRUE.equals(enabled)) {
            throw new RuntimeException("Ce compte a été révoqué : il ne peut plus être réactivé. Créez un nouveau compte si nécessaire.");
        }
        boolean changement = !java.util.Objects.equals(agent.getEnabled(), enabled);

        agent.setEnabled(enabled);
        if (changement) {
            agent.setDateStatut(java.time.LocalDateTime.now());
            agent.setMotifStatut(Boolean.TRUE.equals(enabled) ? null : vide(motif));
        }

        Agent updated = agentRepository.save(agent);

        if (changement) {
            journal.enregistrer(Boolean.TRUE.equals(enabled)
                            ? TypeEvenementSecurite.COMPTE_REACTIVE : TypeEvenementSecurite.COMPTE_SUSPENDU,
                    matricule, Boolean.TRUE.equals(enabled) ? "Compte réactivé"
                            : "Compte suspendu" + (vide(motif) != null ? " : " + motif.trim() : ""));
        }

        return toResponse(updated);
    }

    /**
     * DGI : révocation définitive d'un compte (motif obligatoire). Le
     * compte est désactivé, ses sessions en cours sont refusées dès la
     * requête suivante, et il ne peut plus être réactivé.
     */
    @Override
    public AgentResponse revoquer(String matricule, String motif) {
        if (vide(motif) == null) {
            throw new RuntimeException("Le motif de la révocation est obligatoire.");
        }
        if (matricule.equals(SecurityUtils.getCurrentUser())) {
            throw new RuntimeException("Vous ne pouvez pas révoquer votre propre compte.");
        }
        Agent agent = agentRepository.findByMatricule(matricule)
                .orElseThrow(() -> new RuntimeException("Agent introuvable : " + matricule));
        if (agent.isRevoque()) {
            throw new RuntimeException("Ce compte est déjà révoqué.");
        }
        agent.setEnabled(false);
        agent.setRevoque(true);
        agent.setDateStatut(java.time.LocalDateTime.now());
        agent.setMotifStatut(motif.trim());
        Agent updated = agentRepository.save(agent);
        journal.enregistrer(TypeEvenementSecurite.COMPTE_REVOQUE, matricule,
                "Compte révoqué : " + motif.trim() + " (" + habilitations(updated) + ")");
        return toResponse(updated);
    }

    private static String vide(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    @Override
    @Transactional
    public void delete(String matricule) {

        Agent agent = agentRepository
                .findByMatricule(matricule)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Agent introuvable : "
                                        + matricule
                        )
                );

        // Les notifications de cet agent n'ont aucune autre voie de
        // suppression (pas d'endpoint, pas de purge planifiée) : sans ce
        // nettoyage préalable, la contrainte matricule_destinataire NOT
        // NULL bloquerait systématiquement la suppression de l'agent.
        notificationRepository.deleteByDestinataire_Matricule(matricule);

        // Photo de l'agent (donnée personnelle) : supprimée avec le compte
        entityManager.createQuery("DELETE FROM ImageReferentiel i WHERE i.type = :type AND i.cle = :cle")
                .setParameter("type", com.example.SIGR.entity.ImageReferentiel.Type.PHOTO_AGENT)
                .setParameter("cle", matricule)
                .executeUpdate();

        // Enregistré avant la suppression : le ministère du compte est encore connu
        journal.enregistrer(TypeEvenementSecurite.COMPTE_SUPPRIME, matricule,
                "Compte supprimé : " + agent.getNom() + " " + agent.getPrenoms() + " (" + habilitations(agent) + ")");

        agentRepository.delete(agent);
    }

    // ================= CONTRÔLE D'ATTRIBUTION DE RÔLE =================

    /**
     * Seul un SUPER_ADMIN peut attribuer le rôle SUPER_ADMIN à un agent.
     * Sans ce contrôle, un ADMIN pourrait s'auto-élever (ou élever un
     * tiers) au rôle le plus privilégié du système.
     */
    private void verifierAttributionRole(Role roleDemande) {

        if (roleDemande == Role.SUPER_ADMIN
                && !SecurityUtils.hasAuthority("SUPER_ADMIN")) {

            throw new AccessDeniedException(
                    "Seul un super-administrateur peut attribuer le rôle SUPER_ADMIN"
            );
        }
    }

    // ================= RÉSOLUTION DU PROFIL =================

    /**
     * Le profil métier n'est obligatoire que pour le rôle AGENT
     * (CMMR, CCI, PILOTE, MANAGER_RISQUE, ...). Un ADMIN ou un
     * SUPER_ADMIN n'a pas de profil : son accès vient uniquement de
     * son rôle technique.
     */
    private Profil resoudreProfil(Role role, String codeProfil) {

        boolean profilFourni = codeProfil != null && !codeProfil.isBlank();

        if (role == Role.AGENT && !profilFourni) {
            throw new RuntimeException(
                    "Le profil métier est obligatoire pour un agent"
            );
        }

        if (!profilFourni) {
            return null;
        }

        return profilRepository
                .findByCode(codeProfil)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Profil introuvable : " + codeProfil
                        )
                );
    }

    /**
     * Préfixe de matricule par profil métier. Les profils absents de
     * cette table (Administrateur, Responsable d'action, ou un agent
     * sans profil) gardent l'ancien format générique AGT-XXX.
     */
    private static final java.util.Map<String, String> PREFIXES_MATRICULE_PAR_PROFIL = java.util.Map.of(
            "MANAGER_RISQUE", "RR_",
            "PILOTE", "Pt_",
            "CCI", "CCI_",
            "CMMR", "CMMR_",
            "AUDITEUR", "Au_",
            "RESPONSABLE_ACTION", "RA_",
            "CONTROLEUR_INTERNE", "CI_",
            "RESPONSABLE_RISQUES", "RES_",
            "CORRESPONDANT_RISQUE", "COR_"
    );

    /**
     * Format : <préfixe profil><sigle UA>_<code ministère><séquence sur
     * 3 chiffres>, séquence propre à la combinaison profil + UA.
     * Retombe sur l'ancien format AGT-XXX si le profil n'a pas de
     * préfixe dédié, ou si l'UA/le ministère est manquant.
     */
    private String genererMatricule(Profil profil, UniteAdministrative unite, Ministere ministere) {

        String prefixe = profil != null ? PREFIXES_MATRICULE_PAR_PROFIL.get(profil.getCode()) : null;

        if (prefixe == null || ministere == null) {

            long total = agentRepository.count() + 1;
            String matricule = String.format("AGT-%03d", total);

            while (agentRepository.existsByMatricule(matricule)) {
                total++;
                matricule = String.format("AGT-%03d", total);
            }

            return matricule;
        }

        String sigleUnite = unite.getCode();
        String codeMinistere = ministere.getCode();

        long compteur = agentRepository.countByProfil_CodeAndUnite_Code(profil.getCode(), sigleUnite) + 1;
        String matricule = prefixe + sigleUnite + "_" + codeMinistere + String.format("%03d", compteur);

        while (agentRepository.existsByMatricule(matricule)) {
            compteur++;
            matricule = prefixe + sigleUnite + "_" + codeMinistere + String.format("%03d", compteur);
        }

        return matricule;
    }

    // ================= CONTRÔLE D'ACCÈS PAR MINISTÈRE =================

    /**
     * Un ADMIN ne peut créer/affecter un agent que dans son propre
     * ministère : le code demandé doit correspondre au sien (ou être
     * absent, auquel cas il est complété automatiquement). Le
     * SUPER_ADMIN peut affecter n'importe quel ministère.
     */
    private String resoudreCodeMinistereCible(String codeMinistereDemande) {

        if (SecurityUtils.hasAuthority("SUPER_ADMIN")) {
            return codeMinistereDemande;
        }

        String codeMinistereCourant = SecurityUtils.getCurrentMinistereCode();

        if (codeMinistereDemande != null
                && !codeMinistereDemande.equals(codeMinistereCourant)) {

            throw new AccessDeniedException(
                    "Vous ne pouvez gérer que les agents de votre propre ministère"
            );
        }

        return codeMinistereCourant;
    }

    // ================= RESPONSE =================

    private AgentResponse toResponseRestreinte(Agent agent) {
        AgentResponse r = toResponse(agent);
        r.masquerDonneesPersonnelles();
        return r;
    }

    private AgentResponse toResponse(Agent agent) {
        return construireResponse(agent).withStatut(agent.isRevoque(), agent.getMotifStatut(), agent.getDateStatut());
    }

    private AgentResponse construireResponse(Agent agent) {

       return new AgentResponse(
                agent.getId(),
                agent.getMatricule(),
                agent.getNpi(),
                agent.getNom(),
                agent.getPrenoms(),
                agent.getSexe(),
                agent.getRole(),
                agent.getProfil() != null
                        ? agent.getProfil().getCode()
                        : null,
                agent.getProfil() != null
                        ? agent.getProfil().getLibelle()
                        : null,
                agent.getEnabled(),
                agent.getDateNaissance(),
                agent.getDatePriseService(),
                agent.getUnite() != null
                        ? agent.getUnite().getCode()
                        : null,
                agent.getUnite() != null
                        ? agent.getUnite().getLibelle()
                        : null,
                agent.getMinistere() != null
                        ? agent.getMinistere().getCode()
                        : null,
                agent.getMinistere() != null
                        ? agent.getMinistere().getNom()
                        : null,
                agent.getMinistere() != null
                        ? agent.getMinistere().getSigle()
                        : null,
                agent.getEmail()
        );
    }

    // =========================================================
    // IMPORT EXCEL
    // =========================================================

    private static final String[] COLONNES_IMPORT_AGENT = {
            "NPI", "Nom", "Prénoms", "Sexe", "Rôle", "Code profil",
            "Date de naissance", "Date de prise de service",
            "Code unité", "Code ministère", "Email", "Mot de passe"
    };

    @Override
    public ImportResultResponse importFromExcel(MultipartFile file) {
        List<ImportLigneErreurResponse> echecs = new ArrayList<>();
        int total = 0;
        int succes = 0;

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (ExcelImportUtils.isRowEmpty(row)) continue;

                int numeroLigne = i + 1;
                total++;

                try {
                    AgentRequest request = mapperLigneAgent(row);

                    Set<ConstraintViolation<AgentRequest>> violations = validator.validate(request);
                    if (!violations.isEmpty()) {
                        throw new IllegalArgumentException(
                                violations.iterator().next().getMessage()
                        );
                    }

                    create(request);
                    succes++;
                } catch (Exception e) {
                    echecs.add(new ImportLigneErreurResponse(numeroLigne, e.getMessage()));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Impossible de lire le fichier Excel : " + e.getMessage());
        }

        return new ImportResultResponse(total, succes, echecs);
    }

    private AgentRequest mapperLigneAgent(Row row) {
        AgentRequest request = new AgentRequest();
        request.setNpi(ExcelImportUtils.getString(row, 0));
        request.setNom(ExcelImportUtils.getString(row, 1));
        request.setPrenoms(ExcelImportUtils.getString(row, 2));
        request.setSexe(parserSexe(ExcelImportUtils.getString(row, 3)));
        request.setRole(parserRole(ExcelImportUtils.getString(row, 4)));
        request.setCodeProfil(ExcelImportUtils.getString(row, 5));
        request.setDateNaissance(ExcelImportUtils.getDate(row, 6));
        request.setDatePriseService(ExcelImportUtils.getDate(row, 7));
        request.setCodeUnite(ExcelImportUtils.getString(row, 8));
        request.setCodeMinistere(ExcelImportUtils.getString(row, 9));
        request.setEmail(ExcelImportUtils.getString(row, 10));
        request.setPassword(ExcelImportUtils.getString(row, 11));
        return request;
    }

    private Sexe parserSexe(String valeur) {
        if (valeur == null) return null;
        String v = valeur.trim().toUpperCase();
        if (v.equals("M") || v.equals("MASCULIN")) return Sexe.MASCULIN;
        if (v.equals("F") || v.equals("FEMININ") || v.equals("FÉMININ")) return Sexe.FEMININ;
        throw new IllegalArgumentException(
                "Sexe invalide : " + valeur + " (attendu MASCULIN ou FEMININ)"
        );
    }

    private Role parserRole(String valeur) {
        if (valeur == null) return null;
        try {
            return Role.valueOf(valeur.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Rôle invalide : " + valeur + " (attendu SUPER_ADMIN, ADMIN ou AGENT)"
            );
        }
    }

    @Override
    public byte[] generateImportTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Agents");

            org.apache.poi.ss.usermodel.Font fontEntete = workbook.createFont();
            fontEntete.setBold(true);
            fontEntete.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());

            CellStyle styleEntete = workbook.createCellStyle();
            styleEntete.setFont(fontEntete);
            styleEntete.setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_GREEN.getIndex());
            styleEntete.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);

            Row entete = sheet.createRow(0);
            for (int c = 0; c < COLONNES_IMPORT_AGENT.length; c++) {
                Cell cell = entete.createCell(c);
                cell.setCellValue(COLONNES_IMPORT_AGENT[c]);
                cell.setCellStyle(styleEntete);
                sheet.setColumnWidth(c, 20 * 256);
            }

            Row exemple = sheet.createRow(1);
            String[] valeursExemple = {
                    "1234567890", "Kouassi", "Jean", "MASCULIN", "AGENT", "CORRESPONDANT_RISQUE",
                    "01/01/1990", "01/01/2020", "DGB", "MEF", "jean.kouassi@exemple.gouv", "motdepasse123"
            };
            for (int c = 0; c < valeursExemple.length; c++) {
                exemple.createCell(c).setCellValue(valeursExemple[c]);
            }

            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Impossible de générer le modèle : " + e.getMessage());
        }
    }
}