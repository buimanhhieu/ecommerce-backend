const {
  PutCommand,
  QueryCommand,
  GetCommand,
  UpdateCommand,
  ScanCommand,
} = require("@aws-sdk/lib-dynamodb");
const { docClient } = require("../config/dynamodb");
const { v4: uuidv4 } = require("uuid");

const TABLE = process.env.DYNAMODB_TABLE_REPORTS || "chat_reports";

// Report Reason Enum
const ReportReason = {
  SPAM: "SPAM",
  SCAM: "SCAM",
  FAKE_PRODUCT: "FAKE_PRODUCT",
  HARASSMENT: "HARASSMENT",
  OTHER: "OTHER",
};

// Report Status Enum
const ReportStatus = {
  PENDING: "PENDING",
  RESOLVED: "RESOLVED",
  REJECTED: "REJECTED",
};

const createReport = async ({
  reporterId,
  reportedUserId,
  conversationId,
  reason,
  description,
  evidenceMessages = [],
}) => {
  const reportId = uuidv4();
  const now = new Date().toISOString();

  const item = {
    PK: `REPORT#${reportId}`,
    SK: `#METADATA`,
    reportId,
    reporterId,
    reportedUserId,
    conversationId,
    reason,
    description,
    evidence: evidenceMessages, // Array of message objects
    status: ReportStatus.PENDING,
    adminNote: "",
    createdAt: now,
    updatedAt: now,
    // GSI for querying by reporterId
    GSI1PK: `REPORTER#${reporterId}`,
    GSI1SK: `#${now}#${reportId}`,
    // GSI for querying by conversationId
    GSI2PK: `CONVERSATION#${conversationId}`,
    GSI2SK: `#${now}#${reportId}`,
    // GSI for querying by status
    GSI3PK: `STATUS#${ReportStatus.PENDING}`,
    GSI3SK: `#${now}#${reportId}`,
  };

  await docClient.send(new PutCommand({ TableName: TABLE, Item: item }));
  return item;
};

const getReportById = async (reportId) => {
  const result = await docClient.send(
    new GetCommand({
      TableName: TABLE,
      Key: {
        PK: `REPORT#${reportId}`,
        SK: `#METADATA`,
      },
    })
  );
  return result.Item || null;
};

const getReportsByConversation = async (conversationId, limit = 20, lastKey = null) => {
  const params = {
    TableName: TABLE,
    IndexName: "GSI2",
    KeyConditionExpression: "GSI2PK = :pk AND begins_with(GSI2SK, :sk)",
    ExpressionAttributeValues: {
      ":pk": `CONVERSATION#${conversationId}`,
      ":sk": "#",
    },
    ScanIndexForward: false,
    Limit: limit,
  };

  if (lastKey) {
    params.ExclusiveStartKey = JSON.parse(
      Buffer.from(lastKey, "base64").toString()
    );
  }

  const result = await docClient.send(new QueryCommand(params));

  let nextKey = null;
  if (result.LastEvaluatedKey) {
    nextKey = Buffer.from(JSON.stringify(result.LastEvaluatedKey)).toString(
      "base64"
    );
  }

  return {
    reports: result.Items || [],
    nextKey,
  };
};

const getReportsByStatus = async (
  status = ReportStatus.PENDING,
  limit = 20,
  lastKey = null
) => {
  const params = {
    TableName: TABLE,
    IndexName: "GSI3",
    KeyConditionExpression: "GSI3PK = :pk AND begins_with(GSI3SK, :sk)",
    ExpressionAttributeValues: {
      ":pk": `STATUS#${status}`,
      ":sk": "#",
    },
    ScanIndexForward: false,
    Limit: limit,
  };

  if (lastKey) {
    params.ExclusiveStartKey = JSON.parse(
      Buffer.from(lastKey, "base64").toString()
    );
  }

  const result = await docClient.send(new QueryCommand(params));

  let nextKey = null;
  if (result.LastEvaluatedKey) {
    nextKey = Buffer.from(JSON.stringify(result.LastEvaluatedKey)).toString(
      "base64"
    );
  }

  return {
    reports: result.Items || [],
    nextKey,
  };
};

const updateReportStatus = async (reportId, status, adminNote = "") => {
  const report = await getReportById(reportId);
  if (!report) return null;

  const now = new Date().toISOString();
  const oldStatus = report.status;

  // Update main item
  await docClient.send(
    new UpdateCommand({
      TableName: TABLE,
      Key: {
        PK: `REPORT#${reportId}`,
        SK: `#METADATA`,
      },
      UpdateExpression:
        "SET #status = :status, adminNote = :adminNote, updatedAt = :updatedAt, GSI3PK = :gsi3pk, GSI3SK = :gsi3sk",
      ExpressionAttributeNames: {
        "#status": "status",
      },
      ExpressionAttributeValues: {
        ":status": status,
        ":adminNote": adminNote,
        ":updatedAt": now,
        ":gsi3pk": `STATUS#${status}`,
        ":gsi3sk": `#${now}#${reportId}`,
      },
    })
  );

  return { ...report, status, adminNote, updatedAt: now };
};

const getReportsByReporter = async (reporterId, limit = 20, lastKey = null) => {
  const params = {
    TableName: TABLE,
    IndexName: "GSI1",
    KeyConditionExpression: "GSI1PK = :pk AND begins_with(GSI1SK, :sk)",
    ExpressionAttributeValues: {
      ":pk": `REPORTER#${reporterId}`,
      ":sk": "#",
    },
    ScanIndexForward: false,
    Limit: limit,
  };

  if (lastKey) {
    params.ExclusiveStartKey = JSON.parse(
      Buffer.from(lastKey, "base64").toString()
    );
  }

  const result = await docClient.send(new QueryCommand(params));

  let nextKey = null;
  if (result.LastEvaluatedKey) {
    nextKey = Buffer.from(JSON.stringify(result.LastEvaluatedKey)).toString(
      "base64"
    );
  }

  return {
    reports: result.Items || [],
    nextKey,
  };
};

module.exports = {
  createReport,
  getReportById,
  getReportsByConversation,
  getReportsByStatus,
  updateReportStatus,
  getReportsByReporter,
  ReportReason,
  ReportStatus,
};
