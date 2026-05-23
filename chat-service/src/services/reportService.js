const conversationModel = require("../models/conversationModel");
const messageModel = require("../models/messageModel");
const reportModel = require("../models/reportModel");
const { publishReportCreated } = require("./notificationService");

/**
 * Get the last N messages from a conversation for evidence snapshot
 */
const fetchEvidenceMessages = async (conversationId, limit = 20) => {
  try {
    const result = await messageModel.getMessages(conversationId, null, limit);
    return result.messages || [];
  } catch (err) {
    console.error("Error fetching evidence messages:", err);
    return [];
  }
};

/**
 * Find the reported user in a conversation
 * For private chat: the other user
 * For group: optional (not implemented yet)
 */
const findReportedUser = async (conversationId, reporterId) => {
  try {
    const conversation = await conversationModel.getConversationById(
      conversationId
    );
    if (!conversation) return null;

    // Private chat: reported user is the other party
    if (conversation.conversationType === "PRODUCT" || conversation.conversationType === "DIRECT") {
      // In PRODUCT conversations, userId is the buyer, sellerId is the seller
      // The reported user is the one who is NOT the reporter
      if (conversation.userId === reporterId) {
        return conversation.sellerId;
      } else if (conversation.sellerId === reporterId) {
        return conversation.userId;
      }
    }

    // For groups, we don't auto-assign reported user (can be added later)
    return null;
  } catch (err) {
    console.error("Error finding reported user:", err);
    return null;
  }
};

/**
 * Verify user has access to report a conversation
 */
const verifyReportAccess = async (conversationId, reporterId) => {
  try {
    const userRecord = await conversationModel.getUserConversationRecord(
      reporterId,
      conversationId
    );

    if (userRecord) return userRecord;

    const conversation = await conversationModel.getConversationById(conversationId);
    if (!conversation) {
      throw new Error("Conversation not found or access denied");
    }

    if (conversation.userId !== reporterId && conversation.sellerId !== reporterId) {
      throw new Error("Conversation not found or access denied");
    }

    return conversation;
  } catch (err) {
    throw new Error(err.message || "Access verification failed");
  }
};

/**
 * Main function to submit a report
 */
const submitReport = async ({
  conversationId,
  reporterId,
  reason,
  description,
  evidenceMessageIds = [],
}) => {
  try {
    // Validate conversation access
    const conversation = await verifyReportAccess(conversationId, reporterId);

    // Find the reported user
    const reportedUserId = await findReportedUser(conversationId, reporterId);

    if (!reportedUserId) {
      throw new Error(
        "Reported user could not be determined for this conversation"
      );
    }

    // Check: cannot report self
    if (reportedUserId === reporterId) {
      throw new Error("Cannot report yourself");
    }

    // Fetch last 20 messages for evidence snapshot
    const allMessages = await fetchEvidenceMessages(conversationId, 20);

    // If evidenceMessageIds provided, filter to include only those
    let evidenceMessages = allMessages;
    if (evidenceMessageIds && evidenceMessageIds.length > 0) {
      evidenceMessages = allMessages.filter((msg) =>
        evidenceMessageIds.includes(msg.messageId)
      );
    }

    // Create the report
    const report = await reportModel.createReport({
      reporterId,
      reportedUserId,
      conversationId,
      reason,
      description,
      evidenceMessages,
    });

    // Publish Kafka event
    await publishReportCreated(report);

    return report;
  } catch (err) {
    console.error("Error submitting report:", err);
    throw err;
  }
};

/**
 * Get all reports by conversation (admin view)
 */
const getReportsByConversation = async (conversationId, limit = 20, lastKey) => {
  try {
    return await reportModel.getReportsByConversation(
      conversationId,
      limit,
      lastKey
    );
  } catch (err) {
    console.error("Error getting reports by conversation:", err);
    throw err;
  }
};

/**
 * Get all reports by status (admin dashboard)
 */
const getReportsByStatus = async (status, limit = 20, lastKey) => {
  try {
    return await reportModel.getReportsByStatus(status, limit, lastKey);
  } catch (err) {
    console.error("Error getting reports by status:", err);
    throw err;
  }
};

/**
 * Update report status (admin action)
 */
const updateReportStatus = async (reportId, status, adminNote = "") => {
  try {
    const report = await reportModel.getReportById(reportId);
    if (!report) {
      throw new Error("Report not found");
    }

    return await reportModel.updateReportStatus(reportId, status, adminNote);
  } catch (err) {
    console.error("Error updating report status:", err);
    throw err;
  }
};

/**
 * Get report details
 */
const getReportById = async (reportId) => {
  try {
    return await reportModel.getReportById(reportId);
  } catch (err) {
    console.error("Error getting report:", err);
    throw err;
  }
};

/**
 * Get user's reports (user dashboard)
 */
const getUserReports = async (userId, limit = 20, lastKey) => {
  try {
    return await reportModel.getReportsByReporter(userId, limit, lastKey);
  } catch (err) {
    console.error("Error getting user reports:", err);
    throw err;
  }
};

module.exports = {
  submitReport,
  getReportsByConversation,
  getReportsByStatus,
  updateReportStatus,
  getReportById,
  getUserReports,
  fetchEvidenceMessages,
  findReportedUser,
  verifyReportAccess,
};
