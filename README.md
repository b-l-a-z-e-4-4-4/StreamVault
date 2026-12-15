# StreamVault

StreamVault is a video library with a React frontend and Spring Boot backend.

## Requirements

- Node.js and npm
- Java 21
- MongoDB connection
- Gmail SMTP app password for email sign-in codes
- Cloudinary account for video uploads

## Configuration

See `.env.example` for the backend environment variable names. Set their real values in your local environment or hosting provider. Do not commit credentials.

For the frontend, create `frontend/.env.local` with:

```env
VITE_API_BASE_URL=http://localhost:8080