require('dotenv').config();
const express = require('express');
const cors = require('cors');

const app = express();
const PORT = process.env.PORT || 8088;

app.use(cors());
app.use(express.json());

app.get('/chat/health', (req, res) => {
  res.json({ status: 'ok', service: 'chat-service' });
});

app.listen(PORT, () => {
  console.log(`Chat service running on port ${PORT}`);
});
