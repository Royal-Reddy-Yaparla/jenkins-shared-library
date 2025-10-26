# Jenkins Shared Library

This repository contains **reusable Jenkins pipeline code** for CI/CD automation across multiple projects.

It supports **Java and JavaScript projects** and provides flexibility via **config maps**, enabling teams to reuse pipelines without duplicating code.

---

## Repository Structure

```
(root)
├── vars/
│   ├── JavaCIPipeline.groovy        # CI/CD pipeline functions for Java projects
│   └── JavaScriptCIPipeline.groovy  # CI/CD pipeline functions for JavaScript 
└── README.md
```

---

## Usage in Jenkinsfile

### **Step 1: Load the Shared Library**

```groovy
@Library('my-shared-library') _
```

> Replace `'my-shared-library'` with the name configured in **Jenkins Global Pipeline Libraries**.

---

### **Step 2: Define Config Map**

```groovy
def configMap = [
    project   : "logistics",
    component : "backend",
    repo      : "SurnoiTechnology/jenkins-shared-libraries-test", // DevOps-team will provide
    agentLabel: "BACKEND-1" // DevOps-team will provide
]
```

* `project` → Name of the project
* `component` → Module/service name
* `repo` → GitHub repository
* `agentLabel` → Jenkins node label for running the pipeline

---

### **Step 3: Call the Pipeline Function**

#### **For Java Projects**

```groovy
JavaCIPipeline(configMap)
```

#### **For JavaScript Projects**

```groovy
JavaScriptCIPipeline(configMap)
```

---

## Example Jenkinsfile

```groovy
@Library('my-shared-library') _

def configMap = [
    project   : "logistics",
    component : "backend",
    repo      : "SurnoiTechnology/jenkins-shared-libraries-test",
    agentLabel: "BACKEND-1"
]

JavaCIPipeline(configMap)
```

---

## Features

* **Reusable functions** for CI/CD pipelines across projects
* **Dynamic pipelines** using config maps
* Supports **multibranch pipelines**
* Easily **extendable** with new languages or stages
* Centralized management of **pipeline logic**


##  Example Config Map Usage

```groovy
def configMap = [
    project   : "my-project",
    component : "frontend",
    repo      : "MyOrg/frontend-repo",
    agentLabel: "FRONTEND-1"
]

JavaScriptCIPipeline(configMap)
```

* Jenkinsfile remains **clean and minimal**.
* DevOps team can easily **update repo or agentLabel** without touching the pipeline logic.

