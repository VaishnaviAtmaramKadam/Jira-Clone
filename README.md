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
├── screenshots/     # Application screenshots for this README
└── README.md        # Project documentation
```

## Screenshots and Demo

The screenshots below are taken from the project report and show the application's screens and workflows.

### Screenshot 01

![Jira Clone Screenshot 01](screenshots/screenshot_01.png)

### Screenshot 02

![Jira Clone Screenshot 02](screenshots/screenshot_02.png)

### Screenshot 03

![Jira Clone Screenshot 03](screenshots/screenshot_03.png)

### Screenshot 04

![Jira Clone Screenshot 04](screenshots/screenshot_04.png)

### Screenshot 05

![Jira Clone Screenshot 05](screenshots/screenshot_05.png)

### Screenshot 06

![Jira Clone Screenshot 06](screenshots/screenshot_06.png)

### Screenshot 07

![Jira Clone Screenshot 07](screenshots/screenshot_07.png)

### Screenshot 08

![Jira Clone Screenshot 08](screenshots/screenshot_08.png)

### Screenshot 09

![Jira Clone Screenshot 09](screenshots/screenshot_09.png)

### Screenshot 10

![Jira Clone Screenshot 10](screenshots/screenshot_10.png)

### Screenshot 11

![Jira Clone Screenshot 11](screenshots/screenshot_11.png)

### Screenshot 12

![Jira Clone Screenshot 12](screenshots/screenshot_12.png)

### Screenshot 13

![Jira Clone Screenshot 13](screenshots/screenshot_13.png)

### Screenshot 14

![Jira Clone Screenshot 14](screenshots/screenshot_14.png)

### Screenshot 15

![Jira Clone Screenshot 15](screenshots/screenshot_15.png)

### Screenshot 16

![Jira Clone Screenshot 16](screenshots/screenshot_16.png)

### Screenshot 17

![Jira Clone Screenshot 17](screenshots/screenshot_17.png)

### Screenshot 18

![Jira Clone Screenshot 18](screenshots/screenshot_18.png)

### Screenshot 19

![Jira Clone Screenshot 19](screenshots/screenshot_19.png)

### Screenshot 20

![Jira Clone Screenshot 20](screenshots/screenshot_20.png)

### Screenshot 21

![Jira Clone Screenshot 21](screenshots/screenshot_21.png)

### Screenshot 22

![Jira Clone Screenshot 22](screenshots/screenshot_22.png)

### Screenshot 23

![Jira Clone Screenshot 23](screenshots/screenshot_23.png)

### Screenshot 24

![Jira Clone Screenshot 24](screenshots/screenshot_24.png)

### Screenshot 25

![Jira Clone Screenshot 25](screenshots/screenshot_25.png)

### Screenshot 26

![Jira Clone Screenshot 26](screenshots/screenshot_26.png)

### Screenshot 27

![Jira Clone Screenshot 27](screenshots/screenshot_27.png)

### Screenshot 28

![Jira Clone Screenshot 28](screenshots/screenshot_28.png)

### Screenshot 29

![Jira Clone Screenshot 29](screenshots/screenshot_29.png)

### Screenshot 30

![Jira Clone Screenshot 30](screenshots/screenshot_30.png)

### Screenshot 31

![Jira Clone Screenshot 31](screenshots/screenshot_31.png)

### Screenshot 32

![Jira Clone Screenshot 32](screenshots/screenshot_32.png)

### Screenshot 33

![Jira Clone Screenshot 33](screenshots/screenshot_33.png)

### Screenshot 34

![Jira Clone Screenshot 34](screenshots/screenshot_34.png)

### Screenshot 35

![Jira Clone Screenshot 35](screenshots/screenshot_35.png)

### Screenshot 36

![Jira Clone Screenshot 36](screenshots/screenshot_36.png)

### Screenshot 37

![Jira Clone Screenshot 37](screenshots/screenshot_37.png)

### Screenshot 38

![Jira Clone Screenshot 38](screenshots/screenshot_38.png)

### Screenshot 39

![Jira Clone Screenshot 39](screenshots/screenshot_39.png)

### Screenshot 40

![Jira Clone Screenshot 40](screenshots/screenshot_40.png)

### Screenshot 41

![Jira Clone Screenshot 41](screenshots/screenshot_41.png)

### Screenshot 42

![Jira Clone Screenshot 42](screenshots/screenshot_42.png)

### Screenshot 43

![Jira Clone Screenshot 43](screenshots/screenshot_43.png)

### Screenshot 44

![Jira Clone Screenshot 44](screenshots/screenshot_44.png)

### Screenshot 45

![Jira Clone Screenshot 45](screenshots/screenshot_45.png)

### Screenshot 46

![Jira Clone Screenshot 46](screenshots/screenshot_46.png)

### Screenshot 47

![Jira Clone Screenshot 47](screenshots/screenshot_47.png)

### Screenshot 48

![Jira Clone Screenshot 48](screenshots/screenshot_48.png)

### Screenshot 49

![Jira Clone Screenshot 49](screenshots/screenshot_49.png)

### Screenshot 50

![Jira Clone Screenshot 50](screenshots/screenshot_50.png)

### Screenshot 51

![Jira Clone Screenshot 51](screenshots/screenshot_51.png)

### Screenshot 52

![Jira Clone Screenshot 52](screenshots/screenshot_52.png)

### Screenshot 53

![Jira Clone Screenshot 53](screenshots/screenshot_53.png)

### Screenshot 54

![Jira Clone Screenshot 54](screenshots/screenshot_54.png)

### Screenshot 55

![Jira Clone Screenshot 55](screenshots/screenshot_55.png)

### Screenshot 56

![Jira Clone Screenshot 56](screenshots/screenshot_56.png)

### Screenshot 57

![Jira Clone Screenshot 57](screenshots/screenshot_57.png)

### Screenshot 58

![Jira Clone Screenshot 58](screenshots/screenshot_58.png)

### Screenshot 59

![Jira Clone Screenshot 59](screenshots/screenshot_59.png)

### Screenshot 60

![Jira Clone Screenshot 60](screenshots/screenshot_60.png)

### Screenshot 61

![Jira Clone Screenshot 61](screenshots/screenshot_61.png)

### Screenshot 62

![Jira Clone Screenshot 62](screenshots/screenshot_62.png)

### Screenshot 63

![Jira Clone Screenshot 63](screenshots/screenshot_63.png)

### Screenshot 64

![Jira Clone Screenshot 64](screenshots/screenshot_64.png)

### Screenshot 65

![Jira Clone Screenshot 65](screenshots/screenshot_65.png)

### Screenshot 66

![Jira Clone Screenshot 66](screenshots/screenshot_66.png)

### Screenshot 67

![Jira Clone Screenshot 67](screenshots/screenshot_67.png)

### Screenshot 68

![Jira Clone Screenshot 68](screenshots/screenshot_68.png)

### Screenshot 69

![Jira Clone Screenshot 69](screenshots/screenshot_69.png)

### Screenshot 70

![Jira Clone Screenshot 70](screenshots/screenshot_70.png)

### Screenshot 71

![Jira Clone Screenshot 71](screenshots/screenshot_71.png)

### Screenshot 72

![Jira Clone Screenshot 72](screenshots/screenshot_72.png)

### Screenshot 73

![Jira Clone Screenshot 73](screenshots/screenshot_73.png)

## Future Improvements

Possible improvements include:

- Adding more automated tests for important workflows.
- Improving loading speed and performance.
- Expanding reporting and project analytics.
- Enhancing accessibility and usability.
- Adding more deployment and setup documentation.

## Author

**Vaishnavi Atmaram Kadam**
