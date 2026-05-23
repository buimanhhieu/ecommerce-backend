const reportService = require("../services/reportService");
const { ReportReason, ReportStatus } = require("../models/reportModel");

/**
 * POST /api/chat/conversations/:conversationId/report
 * Submit a report for a conversation or user
 */
const submitReport = async (req, res) => {
  try {
    const { conversationId } = req.params;
    const { reason, description, evidenceMessageIds } = req.body;
    const reporterId = req.userId;

    // Validate inputs
    if (!conversationId || !conversationId.trim()) {
      return res
        .status(400)
        .json({ success: false, error: "conversationId is required" });
    }

    const reasonMap = {
      spam: ReportReason.SPAM,
      scam: ReportReason.SCAM,
      fake_product: ReportReason.FAKE_PRODUCT,
      harassment: ReportReason.HARASSMENT,
      other: ReportReason.OTHER,
    };

    const normalizedReason =
      typeof reason === 'string'
        ? reasonMap[reason.trim().toLowerCase()] || reason.trim().toUpperCase()
        : null;

    if (!normalizedReason || !Object.values(ReportReason).includes(normalizedReason)) {
      return res.status(400).json({
        success: false,
        error: `Invalid reason. Must be one of: ${Object.keys(reasonMap).join(", ")}`,
      });
    }

    if (!description || description.trim().length < 5) {
      return res.status(400).json({
        success: false,
        error: "Description must be at least 5 characters",
      });
    }

    // Submit report
    const report = await reportService.submitReport({
      conversationId,
      reporterId,
      reason: normalizedReason,
      description,
      evidenceMessageIds: evidenceMessageIds || [],
    });

    res.status(201).json({
      reportId: report.reportId,
    });
  } catch (err) {
    console.error("Error in submitReport controller:", err);

    if (err.message.includes("access denied") || err.message.includes("Access denied")) {
      return res
        .status(403)
        .json({ success: false, error: "Access denied" });
    }

    if (err.message.includes("not found") || err.message.includes("not found")) {
      return res
        .status(404)
        .json({ success: false, error: err.message });
    }

    if (err.message.includes("Cannot report yourself")) {
      return res
        .status(400)
        .json({ success: false, error: err.message });
    }

    if (err.message.includes("Reported user could not be determined")) {
      return res
        .status(400)
        .json({ success: false, error: err.message });
    }

    res.status(500).json({ success: false, error: err.message });
  }
};

/**
 * GET /api/chat/conversations/:conversationId/reports
 * Get all reports for a conversation (admin)
 */
const getConversationReports = async (req, res) => {
  try {
    const { conversationId } = req.params;
    const limit = parseInt(req.query.limit) || 20;
    const lastKey = req.query.lastKey || null;

    if (!conversationId || !conversationId.trim()) {
      return res
        .status(400)
        .json({ success: false, error: "conversationId is required" });
    }

    const result = await reportService.getReportsByConversation(
      conversationId,
      limit,
      lastKey
    );

    res.json({
      success: true,
      data: result.reports,
      nextKey: result.nextKey,
    });
  } catch (err) {
    console.error("Error in getConversationReports controller:", err);
    res.status(500).json({ success: false, error: err.message });
  }
};

/**
 * GET /api/chat/admin/reports
 * Get all reports filtered by status (admin dashboard)
 */
const getReports = async (req, res) => {
  try {
    const status = req.query.status || ReportStatus.PENDING;
    const limit = parseInt(req.query.limit) || 20;
    const lastKey = req.query.lastKey || null;

    if (!Object.values(ReportStatus).includes(status)) {
      return res.status(400).json({
        success: false,
        error: `Invalid status. Must be one of: ${Object.values(ReportStatus).join(", ")}`,
      });
    }

    const result = await reportService.getReportsByStatus(
      status,
      limit,
      lastKey
    );

    res.json({
      success: true,
      data: result.reports,
      nextKey: result.nextKey,
    });
  } catch (err) {
    console.error("Error in getReports controller:", err);
    res.status(500).json({ success: false, error: err.message });
  }
};

/**
 * GET /api/chat/admin/reports/:reportId
 * Get a single report details
 */
const getReportDetail = async (req, res) => {
  try {
    const { reportId } = req.params;

    if (!reportId || !reportId.trim()) {
      return res
        .status(400)
        .json({ success: false, error: "reportId is required" });
    }

    const report = await reportService.getReportById(reportId);

    if (!report) {
      return res
        .status(404)
        .json({ success: false, error: "Report not found" });
    }

    res.json({ success: true, data: report });
  } catch (err) {
    console.error("Error in getReportDetail controller:", err);
    res.status(500).json({ success: false, error: err.message });
  }
};

/**
 * PATCH /api/chat/admin/reports/:reportId
 * Update report status (admin action)
 */
const updateReportStatus = async (req, res) => {
  try {
    const { reportId } = req.params;
    const { status, adminNote } = req.body;

    if (!reportId || !reportId.trim()) {
      return res
        .status(400)
        .json({ success: false, error: "reportId is required" });
    }

    if (!status || !Object.values(ReportStatus).includes(status)) {
      return res.status(400).json({
        success: false,
        error: `Invalid status. Must be one of: ${Object.values(ReportStatus).join(", ")}`,
      });
    }

    const report = await reportService.updateReportStatus(
      reportId,
      status,
      adminNote || ""
    );

    res.json({
      success: true,
      message: "Report status updated successfully",
      data: report,
    });
  } catch (err) {
    console.error("Error in updateReportStatus controller:", err);

    if (err.message.includes("not found")) {
      return res
        .status(404)
        .json({ success: false, error: err.message });
    }

    res.status(500).json({ success: false, error: err.message });
  }
};

/**
 * GET /api/chat/my-reports
 * Get user's own reports
 */
const getUserReports = async (req, res) => {
  try {
    const userId = req.userId;
    const limit = parseInt(req.query.limit) || 20;
    const lastKey = req.query.lastKey || null;

    const result = await reportService.getUserReports(userId, limit, lastKey);

    res.json({
      success: true,
      data: result.reports,
      nextKey: result.nextKey,
    });
  } catch (err) {
    console.error("Error in getUserReports controller:", err);
    res.status(500).json({ success: false, error: err.message });
  }
};

module.exports = {
  submitReport,
  getConversationReports,
  getReports,
  getReportDetail,
  updateReportStatus,
  getUserReports,
};
