# Jira Clone – Project Management & Issue Tracking System

A full-stack web application inspired by Jira. It helps teams organize projects, create and assign issues, track work, and collaborate from one place.

## Project Overview

Managing project tasks through separate documents or messages can make it difficult to follow progress and responsibilities. This application brings project and issue information together with boards, sprints, worklogs, notifications, and team features.

This project was developed as part of full-stack web development internship work.

## Live Application and Source Code

- **Live Application:** https://jira-clone-rho-amber.vercel.app
- **GitHub Repository:** https://github.com/VaishnaviAtmaramKadam/Jira-Clone

The frontend is deployed on Vercel and the backend is hosted on Render. The backend may take some time to respond after being inactive on its free hosting plan.

## Technology Stack

| Area | Technologies |
|---|---|
| Frontend | Next.js, React.js, TypeScript, Tailwind CSS |
| Backend | Java, Spring Boot, REST APIs, WebSocket |
| Database | MongoDB |
| Development Tools | Git, GitHub, VS Code, Maven, Postman |
| Deployment | Vercel (frontend), Render (backend) |

## Key Features

- **Kanban Board:** View and manage issues by status.
- **Backlog and Sprints:** Organize work and manage sprint activities.
- **Project and Team Management:** Manage projects and team members.
- **Issue Management:** Create, update, assign, and track issues.
- **Parent Tasks and Subtasks:** Break larger work into smaller tasks.
- **Dependencies and Blockers:** Link related issues and manage task order.
- **Time Tracking and Worklogs:** Record time spent on tasks.
- **User Profiles:** Manage user profile and account-related information.
- **Real-Time Collaboration:** Receive project updates through WebSocket communication.
- **Notifications:** View in-app notifications for important activities.
- **Attachments:** Add task-related files with access controls.
- **Responsive Interface:** Use the application on desktop, tablet, and mobile screens.

## Project Architecture

The application is divided into frontend and backend parts. The frontend provides the user interface and sends requests to the backend. The backend handles application logic, API requests, and database operations. WebSocket communication supports real-time updates.

```mermaid
flowchart TD
    U[User / Browser] --> F[Frontend - Next.js, React, TypeScript]
    F -->|REST API Requests| B[Backend - Java, Spring Boot]
    F <-->|WebSocket Updates| B
    B --> D[(MongoDB Database)]
```

## Project Structure

```text
Jira-Clone/
├── client/          # Frontend application
├── server/          # Backend application
└── README.md        # Project documentation
```

## Screenshots and Demo

Visit the [Live Application](https://jira-clone-rho-amber.vercel.app) to explore the interface and project workflow. Screenshots or a walkthrough video can be added here when available.

## Future Improvements

Possible improvements include:

- Adding more automated tests for important workflows.
- Improving loading speed and performance.
- Expanding reporting and project analytics.
- Enhancing accessibility and usability.
- Adding more deployment and setup documentation.

## Author

**Vaishnavi Atmaram Kadam**
