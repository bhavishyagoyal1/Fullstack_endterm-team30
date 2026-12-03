# 🗣️ Munim AI - Voice Note Khata

Turn Hindi, Hinglish, and English voice notes or texts into a shopkeeper's ledger entries with AI-powered transcription and intelligent intent extraction.

## 📋 Project Overview

Munim AI is an AI-powered accounting system designed for shopkeepers. It processes WhatsApp voice messages and text messages, transcribes them using OpenAI Whisper, extracts transaction intents, and maintains a complete ledger with compensating entries for undo functionality.

## 🚀 Technology Stack

### Backend
- **Spring Boot 3.2.0**
- **Spring Data JPA** - Database persistence
- **Spring Security** - Authentication & authorization
- **JWT** - Token-based authentication
- **OpenAI Whisper API** - Voice transcription
- **MySQL/PostgreSQL** - Production database
- **H2** - Development/testing database

### Frontend
- **HTML5, CSS3, JavaScript (ES6+)**
- **Fetch API** - HTTP client
- **Responsive Design** - Mobile-friendly UI

### Authentication
- **JWT (JSON Web Tokens)**
- **BCrypt** - Password hashing
- **Role-based Access Control (RBAC)**

### Database
- **MySQL 8.0+** / **PostgreSQL 13+**
- **H2** (for development)

## 📁 Folder Structure

```
munim-ai-voice-note-khata/
│
├── backend/                    # Spring Boot backend application
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/munimkhata/
│   │   │   │   ├── Application.java
│   │   │   │   ├── controller/      # REST controllers
│   │   │   │   ├── service/         # Business logic
│   │   │   │   ├── model/           # JPA entities
│   │   │   │   ├── repository/      # Data repositories
│   │   │   │   └── dto/             # Data transfer objects
│   │   │   └── resources/
│   │   │       ├── application.yml
│   │   │       └── application-dev.yml
│   │   └── test/
│   └── pom.xml                 # Maven dependencies
│
├── authentication/             # Authentication & security module
│   ├── src/main/java/com/munimkhata/security/
│   │   ├── SecurityConfig.java
│   │   ├── jwt/                # JWT implementation
│   │   ├── model/              # User model
│   │   ├── repository/         # User repository
│   │   ├── service/            # Auth services
│   │   ├── controller/         # Auth endpoints
│   │   └── dto/                # Auth DTOs
│   ├── pom.xml
│   └── README.md
│
├── database/                   # Database schemas and scripts
│   ├── schema.sql              # Database schema
│   ├── seed_data.sql           # Sample data
│   └── README.md               # Database documentation
│
├── frontend/                   # Web dashboard
│   ├── index.html              # Main HTML
│   ├── css/
│   │   └── styles.css          # All styling
│   ├── js/
│   │   ├── api.js              # API service layer
│   │   └── app.js              # Application logic
│   └── README.md
│
└── README.md                   # This file
```

## 🛠️ Setup Instructions

### Prerequisites
- Java 17 or higher
- Maven 3.8+
- MySQL 8.0+ or PostgreSQL 13+
- Node.js (optional, for frontend development server)
- OpenAI API Key (for Whisper transcription)

### 1. Database Setup

#### Using MySQL:
```bash
mysql -u root -p
CREATE DATABASE munimkhata;
CREATE USER 'munimuser'@'localhost' IDENTIFIED BY 'munimpass';
GRANT ALL PRIVILEGES ON munimkhata.* TO 'munimuser'@'localhost';
FLUSH PRIVILEGES;
EXIT;

# Load schema
mysql -u munimuser -p munimkhata < database/schema.sql

# Load seed data (optional)
mysql -u munimuser -p munimkhata < database/seed_data.sql
```

#### Using PostgreSQL:
```bash
sudo -u postgres psql
CREATE DATABASE munimkhata;
CREATE USER munimuser WITH ENCRYPTED PASSWORD 'munimpass';
GRANT ALL PRIVILEGES ON DATABASE munimkhata TO munimuser;
\q

# Load schema
psql -U munimuser -d munimkhata -f database/schema.sql

# Load seed data (optional)
psql -U munimuser -d munimkhata -f database/seed_data.sql
```

### 2. Backend Configuration

Edit `backend/src/main/resources/application.yml`:

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/munimkhata
    username: munimuser
    password: munimpass

openai:
  api-key: your-openai-api-key-here

whatsapp:
  webhook:
    verify-token: your-secret-verify-token
  allowed-senders:
    - "+1234567890"  # Add WhatsApp numbers

jwt:
  secret: your-secret-key-at-least-256-bits
  expiration: 86400000  # 24 hours
```

### 3. Build and Run Backend

```bash
cd backend
mvn clean install
mvn spring-boot:run
```

Backend will start at: http://localhost:8080

### 4. Run Frontend

#### Option A: Standalone
```bash
cd frontend
# Using Python
python -m http.server 3000

# Or using Node.js
npx http-server -p 3000
```

Frontend will be at: http://localhost:3000

#### Option B: Serve from Spring Boot
Copy frontend files to `backend/src/main/resources/static/` and access at http://localhost:8080

### 5. Test Login Credentials

Default users (from seed data):
- **Admin**: username: `admin`, password: `admin123`
- **Shop Owner**: username: `shopowner`, password: `admin123`

## 🔌 API Documentation

### Authentication Endpoints

#### POST /api/auth/register
Register a new user.

**Request:**
```json
{
  "username": "shopowner1",
  "email": "owner@shop.com",
  "password": "securePassword123"
}
```

**Response:**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "username": "shopowner1",
  "email": "owner@shop.com",
  "role": "SHOP_OWNER"
}
```

#### POST /api/auth/login
Authenticate user.

**Request:**
```json
{
  "username": "shopowner1",
  "password": "securePassword123"
}
```

### Contact Endpoints

#### GET /api/contacts
Get all contacts.

**Headers:** `Authorization: Bearer <token>`

**Response:**
```json
[
  {
    "id": 1,
    "phoneNumber": "+919876543210",
    "name": "Ramesh Kumar",
    "balance": 2500.00
  }
]
```

#### GET /api/contacts/{id}/ledger
Get ledger entries for a specific contact.

### Ledger Endpoints

#### GET /api/ledger
Get all ledger entries.

**Response:**
```json
[
  {
    "id": 1,
    "contactName": "Ramesh Kumar",
    "contactPhone": "+919876543210",
    "entryType": "DEBIT",
    "amount": 2500.00,
    "balanceAfter": 2500.00,
    "description": "Sold 50kg rice on credit",
    "transactionDate": "2024-01-15T10:30:00",
    "reversed": false
  }
]
```

#### POST /api/ledger/{id}/reverse
Reverse (undo) a ledger entry.

### WhatsApp Webhook

#### GET /api/webhooks/whatsapp
Webhook verification endpoint.

#### POST /api/webhooks/whatsapp
Receive WhatsApp messages.

## 📊 Data Model

### Core Entities

1. **Contact**: Customer information with current balance
2. **InboundMessage**: WhatsApp messages received
3. **Transcript**: Transcribed and parsed messages
4. **PendingConfirmation**: Ambiguous transactions requiring confirmation
5. **LedgerEntry**: Financial transactions with audit trail
6. **User**: Authentication and authorization

### Ledger Entry Types

- **DEBIT**: Customer owes us money (sale on credit)
- **CREDIT**: Customer paid us or we owe them
- **REVERSAL**: Compensating entry to undo a transaction

### Balance Convention

- **Positive Balance**: Customer owes us money
- **Negative Balance**: We owe customer money (advance received)
- **Zero Balance**: All transactions settled

## 👥 Team Collaboration with Git

This project is designed for a 4-member team. Each member can work on their assigned component:

### Team Member Responsibilities

1. **Backend Developer**: Works on `backend/` folder
2. **Frontend Developer**: Works on `frontend/` folder
3. **Database Engineer**: Works on `database/` folder
4. **Security Engineer**: Works on `authentication/` folder

### Git Workflow

```bash
# Clone the repository
git clone <repository-url>
cd munim-ai-voice-note-khata

# Create your feature branch
git checkout -b feature/backend-improvements
git checkout -b feature/frontend-ui
git checkout -b feature/database-optimization
git checkout -b feature/auth-enhancement

# Work on your assigned folder
cd backend/  # or frontend/, database/, authentication/

# Make changes and commit
git add backend/
git commit -m "Add voice transcription service"

# Push to your branch
git push origin feature/backend-improvements

# Create Pull Request on GitHub
```

### Branch Strategy
- `main`: Production-ready code
- `develop`: Integration branch
- `feature/*`: Individual feature branches
- `hotfix/*`: Critical bug fixes

## 🧪 Testing

### Manual Testing

1. Register a new user
2. Send a test WhatsApp message (or use the API directly)
3. View contacts dashboard
4. Check ledger entries
5. Test reversal functionality

### Test Users

Use seed data credentials:
- Username: `shopowner`
- Password: `admin123`

### Sample API Test (using cURL)

```bash
# Login
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"shopowner","password":"admin123"}'

# Get contacts (replace <TOKEN> with JWT from login)
curl -X GET http://localhost:8080/api/contacts \
  -H "Authorization: Bearer <TOKEN>"
```

## 🔧 Configuration Files

### application.yml (Backend)
- Database connection
- JWT settings
- OpenAI API key
- WhatsApp webhook configuration

### Security Configuration
- JWT secret key (256-bit minimum)
- Token expiration time
- CORS settings

## 🚀 Deployment

### Production Checklist

1. ✅ Change JWT secret to a strong random key
2. ✅ Update OpenAI API key
3. ✅ Configure production database
4. ✅ Set up WhatsApp Business API webhook
5. ✅ Enable HTTPS
6. ✅ Set up database backups
7. ✅ Configure logging
8. ✅ Set up monitoring

### Environment Variables

```bash
# For production deployment
export SPRING_DATASOURCE_URL=jdbc:mysql://prod-db:3306/munimkhata
export SPRING_DATASOURCE_USERNAME=munimuser
export SPRING_DATASOURCE_PASSWORD=strongpassword
export OPENAI_API_KEY=sk-...
export JWT_SECRET=your-256-bit-secret
export WHATSAPP_VERIFY_TOKEN=your-verify-token
```

## 📝 License

This project is for educational purposes.

## 🤝 Contributing

1. Fork the repository
2. Create your feature branch
3. Commit your changes
4. Push to the branch
5. Create a Pull Request

## 📞 Support

For issues and questions:
- Check component-specific README files
- Review API documentation
- Consult database schema documentation

## 🎯 Demo Checklist

- [x] Replay duplicate messages
- [x] Confirm ambiguous amounts
- [x] Reverse original entry with auditable trail
- [x] Contact dashboard with balances
- [x] Audit view for transcripts and confirmation status

## ✨ Features Implemented

✅ WhatsApp webhook integration with message deduplication  
✅ Audio transcription using OpenAI Whisper  
✅ Structured intent extraction (Hindi/Hinglish/English)  
✅ Ambiguity detection and confirmation workflow  
✅ Transactional ledger with compensating entries  
✅ Contact dashboard with balance tracking  
✅ JWT-based authentication  
✅ Role-based access control  
✅ Audit trail for all transactions  
✅ Responsive web dashboard  
✅ Database schema with proper indexing  

---

**Built with ❤️ for Indian Shopkeepers**
