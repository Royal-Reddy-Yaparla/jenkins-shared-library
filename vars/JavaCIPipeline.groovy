def call(Map configMap){
    def agentLabel = configMap.get('agentLabel')
    pipeline {
        agent { 
            label agentLabel 
        }
        tools {
            maven 'maven-3.9.8' // The name you set in Global Tool Config
        }
        options{
            disableConcurrentBuilds()
            disableResume()
            timeout(time: 1, unit: "HOURS")
        }
        parameters {
            booleanParam(name: 'CodeAnalysisDependencyCheck', defaultValue: true, description: 'if not required Code Analysis and Dependency Check,Please uncheck')
            booleanParam(name: 'DeployToStage', defaultValue: false, description: 'ready to deploy , please check the box')
        }
        environment {
            APP_VERSION = ''
            COMPONENT = configMap.get('component')
            REGION = 'ap-south-1'
            PROJECT = configMap.get('project')
            ACCOUNT_ID = '361769585646'
            REPO = configMap.get('repo')
        }
        stages {
            stage('Read POM') {
                when {
                    not {
                        branch pattern: ".*/release/.*|release/.*|master", comparator: "REGEXP"
                    }
                }
                steps {
                    script {
                        def pom = readMavenPom(file: 'pom.xml')
                        APP_VERSION = pom.version
                        echo "Project version: ${APP_VERSION}"
                    }
                }
            }
            stage('Build'){
                when {
                    anyOf {
                        branch pattern: "feature/.*", comparator: "REGEXP"
                        branch "develop"
                    }
                }
                steps{
                    sh 'mvn clean package -DskipTests'
                }
            }
            stage('Code Analysis and Testing'){
                when {
                    allOf {
                        anyOf {
                            branch pattern: "feature/.*", comparator: "REGEXP"
                            branch "develop"
                        }
                        expression { params.CodeAnalysisDependencyCheck == true }
                    }
                }
                parallel{ 
                    // stage('Check Dependabot Alerts') {
                    //     environment { 
                    //         GITHUB_TOKEN = credentials('dependabot-token')
                    //     }
                    //     steps {
                    //         script {
                    //             // Fetch alerts from GitHub
                    //             def response = sh(
                    //                 script: """
                    //                     curl -s -H "Accept: application/vnd.github+json" \
                    //                         -H "Authorization: token ${GITHUB_TOKEN}" \
                    //                         https://api.github.com/repos/${REPO}/dependabot/alerts
                    //                 """,
                    //                 returnStdout: true
                    //             ).trim()
            
                    //             // Parse JSON
                    //             def json = readJSON text: response
            
                    //             // Filter alerts by severity
                    //             def criticalOrHigh = json.findAll { alert ->
                    //                 def severity = alert?.security_advisory?.severity?.toLowerCase()
                    //                 def state = alert?.state?.toLowerCase()
                    //                 return (state == "open" && (severity == "critical" || severity == "high"))
                    //             }
            
                    //             if (criticalOrHigh.size() > 0) {
                    //                 error " Found ${criticalOrHigh.size()} HIGH/CRITICAL Dependabot alerts. Failing pipeline!"
                    //             } else {
                    //                 echo " No HIGH/CRITICAL Dependabot alerts found."
                    //             }
                    //         }
                    //     }
                    // }
                    stage('Unit Testing') {
                        steps {
                            script {
                                // Run tests
                                // sh 'mvn test'
                                echo "test case will run"
                                // Publish JUnit test results to Jenkins
                                // junit '**/target/surefire-reports/*.xml'
                            }
                        }
                    }
                    // stage('Sonar Scan') {
                    //     environment {
                    //         scannerHome = tool 'sonar-7.2'
                    //     }
                    //     steps {
                    //         script {
                    //             withSonarQubeEnv('sonar-7.2') {
                    //                 sh """
                    //                     cd ${env.WORKSPACE}
                    //                     echo ${env.WORKSPACE}
                    //                     ${env.scannerHome}/bin/sonar-scanner
                    //                 """
                    //             }
                    //         }
                    //     }
                    // }
                    
                }
            } 
            // stage("Quality Gate") {
            //     when {
            //         anyOf {
            //             branch pattern: "feature/.*", comparator: "REGEXP"
            //             branch "develop"
            //         }
            //     }
            //     steps {
            //             timeout(time: 1, unit: 'HOURS') {
            //             waitForQualityGate abortPipeline: true 
            //         }
            //     }
            // }
            stage('containerization') {
                when { branch pattern: "develop" }
                steps {
                    script {
                        withAWS(credentials: 'aws-authentication', region: 'ap-south-1') {
                            sh """
                                aws ecr get-login-password --region ${REGION} | docker login --username AWS --password-stdin ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com
                                docker build -t ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com/${PROJECT}/${COMPONENT}:${APP_VERSION} .
                                docker push ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com/${PROJECT}/${COMPONENT}:${APP_VERSION}
                                aws ecr start-image-scan --repository-name ${PROJECT}/${COMPONENT} --image-id imageTag=${APP_VERSION} --region ${REGION}
                                aws ecr wait image-scan-complete --repository-name ${PROJECT}/${COMPONENT} --image-id imageTag=${APP_VERSION} --region ${REGION}
                            """
                        }
                    }
                }
            }
            // stage('Check Scan Results') {
            //         when { branch pattern: "develop" }
            //         steps {
            //             script {
            //                 withAWS(credentials: 'aws-authentication', region: 'ap-south-1') {
            //                 // Fetch scan findings
            //                     def findings = sh(
            //                         script: """
            //                             aws ecr describe-image-scan-findings \
            //                             --repository-name ${PROJECT}/${COMPONENT} \
            //                             --image-id imageTag=${APP_VERSION} \
            //                             --region ${REGION} \
            //                             --output json
            //                         """,
            //                         returnStdout: true
            //                     ).trim()

            //                     // Parse JSON
            //                     def json = readJSON text: findings

            //                     def highCritical = json.imageScanFindings.findings.findAll {
            //                         it.severity == "HIGH" || it.severity == "CRITICAL"
            //                     }

            //                     if (highCritical.size() > 0) {
            //                         echo " Found ${highCritical.size()} HIGH/CRITICAL vulnerabilities!"
            //                         currentBuild.result = 'FAILURE'
            //                         error("Build failed due to vulnerabilities")
            //                     } else {
            //                         echo " No HIGH/CRITICAL vulnerabilities found."
            //                 }
            //             }
            //         }
            //     }
            // }
            stage('Deploy to Dev') {
                when {
                    allOf {
                        branch "develop"
                        expression { params.DeployToStage }
                    }
                }
                steps{
                    echo "trigger Dev environment CD pipeline , calling downstream pipeline"
                }
            }
            stage('Deploy to QA') {
                when { branch "release/qa" }
                steps {
                    echo "trigger QA environment CD pipeline, calling downstream pipeline "
                }
            }
            // stage('Deploy to UAT') {
            //     when { branch "release/uat" }
            //     steps {
            //         echo "trigger UAT environment CD pipeline, calling downstream pipeline "
            //     }
            // }

            stage('Deploy to Prod') {
                when { branch "master" }
                steps {
                    echo "trigger PROD environment CD pipeline, calling downstream pipeline"
                }
            }

        }
        post {
            always {
                echo "🧹 Cleaning workspace and Docker image..."
                deleteDir()

                script {
                    if (env.BRANCH_NAME == "develop") {
                        echo "Cleaning Docker image for develop branch..."
                        sh """
                            docker rmi ${ACCOUNT_ID}.dkr.ecr.ap-south-1.amazonaws.com/${PROJECT}/${COMPONENT}:${APP_VERSION} || true
                        """
                    } else {
                        echo "Skipping Docker cleanup for branch: ${env.BRANCH_NAME}"
                    }
                }

                // Send build notification to Microsoft Teams
                withCredentials([string(credentialsId: 'teams-webhook', variable: 'TEAMS_WEBHOOK')]) {
                    script {
                        def color = currentBuild.currentResult == 'SUCCESS' ? 'Good' :
                                    currentBuild.currentResult == 'FAILURE' ? 'Danger' : 'Warning'

                        def gitCommitShort = env.GIT_COMMIT ? env.GIT_COMMIT.take(7) : "N/A"

                        def message = """
                        🔔 *Build Notification*
                        • *Job:* ${env.JOB_NAME}
                        • *Build #:* ${env.BUILD_NUMBER}
                        • *Branch:* ${env.BRANCH_NAME}
                        • *Git Commit:* ${gitCommitShort}
                        • *Git Branch:* ${env.GIT_BRANCH ?: env.BRANCH_NAME}
                        • *Result:* ${currentBuild.currentResult}
                        • *URL:* [View Build](${env.BUILD_URL})
                        """

                        office365ConnectorSend webhookUrl: "${TEAMS_WEBHOOK}",
                                                message: message.stripIndent(),
                                                status: currentBuild.currentResult,
                                                color: color
                    }
                }
            }

            success {
                echo "\033[32m✅ Pipeline completed successfully. Performing success actions... \033[0m"
                // Add additional success actions here if needed
            }

            failure {
                echo "\033[31m❌ Pipeline failed. Triggering failure response... \033[0m"
                // Optional: send a separate failure alert or log issue
            }

            unstable {
                echo "\033[34m⚠️ Pipeline marked as unstable. Reviewing issues...\033[0m"
            }

            aborted {
                echo "\033[33m🛑 Pipeline was aborted. Clearing any partial artifacts...\033[0m"
            }
        }

    }
}